#!/usr/bin/env python3
import argparse
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
import hashlib
import json
import math
import os
from pathlib import Path
import threading
import time
import uuid

import requests

import fuseki

API = os.environ.get("API_URL", "http://localhost:8196/v1").rstrip("/")
TOKEN_URL = os.environ.get(
    "TOKEN_URL", "http://localhost:8193/realms/simpl/protocol/openid-connect/token"
)
LOCAL = threading.local()


class Tokens:
    def __init__(self):
        self.lock = threading.Lock()
        self.value = None
        self.expiry = 0

    def get(self):
        with self.lock:
            if self.value is None or time.monotonic() >= self.expiry:
                response = requests.post(
                    TOKEN_URL,
                    data={
                        "grant_type": "password",
                        "client_id": os.environ.get("TOKEN_CLIENT", "vocabulary-tests"),
                        "username": "ga-admin",
                        "password": "Password1!",
                    },
                    timeout=15,
                )
                response.raise_for_status()
                body = response.json()
                self.value = body["access_token"]
                self.expiry = time.monotonic() + max(1, int(body.get("expires_in", 300)) - 30)
            return self.value


def session(tokens):
    value = getattr(LOCAL, "session", None)
    if value is None:
        value = requests.Session()
        LOCAL.session = value
    value.headers["Authorization"] = f"Bearer {tokens.get()}"
    return value


def turtle(name, tag, target):
    prefix = "@prefix skos: <http://www.w3.org/2004/02/skos/core#> .\n"
    lines = [prefix]
    size = len(prefix.encode())
    index = 0
    while True:
        line = (
            f"<urn:load:{name}:{tag}:{index}> a skos:Concept ; "
            f"skos:prefLabel \"Load {tag} {index}\"@en .\n"
        )
        length = len(line.encode())
        if size + length > target:
            break
        lines.append(line)
        size += length
        index += 1
    remaining = target - size
    if remaining == 1:
        lines.append(" ")
    elif remaining == 2:
        lines.append("#\n")
    elif remaining > 2:
        lines.append("#" + "x" * (remaining - 2) + "\n")
    value = "".join(lines).encode()
    assert len(value) == target, (len(value), target)
    return value


def perform(operation, method, path, tokens, expected=200, **kwargs):
    started = time.monotonic()
    status = None
    error = None
    try:
        response = session(tokens).request(method, API + path, timeout=60, **kwargs)
        status = response.status_code
        if status != expected:
            error = f"HTTP {status}: {response.text[:400]}"
    except Exception as exception:
        error = f"{type(exception).__name__}: {exception}"
    return {
        "operation": operation,
        "seconds": time.monotonic() - started,
        "ok": error is None,
        "status": status,
        "error": error,
    }


def require(record):
    if not record["ok"]:
        raise RuntimeError(f"{record['operation']}: {record['error']}")
    return record


def upload(tokens, name, tag, size, operation, description):
    data = {"description": description, "changelog": f"Change {tag}."}
    files = {"vocabularyFile": (f"{name}-{tag}.ttl", turtle(name, tag, size), "text/turtle")}
    if operation == "create":
        data["name"] = name
        path = "/vocabularies"
    else:
        path = f"/vocabularies/{name}/versions"
    return perform(operation, "POST", path, tokens, 201, data=data, files=files)


def read(tokens, operation, names, index):
    name = names[index % len(names)]
    if operation == "list":
        return perform(operation, "GET", "/vocabularies?page=1&pageSize=20&sort=name", tokens)
    if operation == "details":
        return perform(operation, "GET", f"/vocabularies/{name}", tokens)
    if operation == "versions":
        return perform(operation, "GET", f"/vocabularies/{name}/versions?page=1&pageSize=20", tokens)
    if operation == "download":
        return perform(operation, "GET", f"/content/{name}/versions/1", tokens)
    if operation == "search":
        return perform(
            operation,
            "POST",
            "/vocabularies/searches",
            tokens,
            json={"items": [{"name": name}, {"name": name, "version": 1}]},
        )
    raise ValueError(operation)


def wait_ready(tokens):
    deadline = time.monotonic() + 90
    while time.monotonic() < deadline:
        try:
            response = session(tokens).get(API + "/health", timeout=5)
            if response.status_code == 200 and response.json().get("status") == "UP":
                return
        except Exception:
            pass
        time.sleep(1)
    raise RuntimeError("The API did not become ready within 90 seconds")


def total_vocabularies(tokens):
    response = session(tokens).get(API + "/vocabularies?page=1&pageSize=1", timeout=30)
    response.raise_for_status()
    return int(response.json()["total"])


def save_json(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    temporary = path.with_suffix(path.suffix + ".tmp")
    temporary.write_text(json.dumps(value, indent=2) + "\n", encoding="utf-8")
    temporary.replace(path)


def seed_vocabulary(index, run_id, versions, tokens):
    name = f"Load{run_id}S{index:04d}"
    existing = session(tokens).get(f"{API}/vocabularies/{name}", timeout=30)
    if existing.status_code == 200:
        first = int(existing.json()["version"]) + 1
    elif existing.status_code == 404:
        first = 1
    else:
        raise RuntimeError(f"Seed lookup for {name}: HTTP {existing.status_code}: {existing.text[:400]}")
    if first > versions + 1:
        raise RuntimeError(f"Seed {name} has a version above the requested shape")
    for version in range(first, versions + 1):
        operation = "create" if version == 1 else "newVersion"
        require(upload(tokens, name, f"S{index:04d}V{version}", 10240, operation, f"Seed {version}"))
    return name


def nq_text(value):
    escaped = (
        value.replace("\\", "\\\\")
        .replace('"', '\\"')
        .replace("\n", "\\n")
        .replace("\r", "\\r")
        .replace("\t", "\\t")
    )
    return f'"{escaped}"'


def write_bulk_records(state, start, path):
    run_id = state["runId"]
    versions = state["versions"]
    created = state.setdefault(
        "seedTimestamp", datetime.now(timezone.utc).isoformat(timespec="seconds").replace("+00:00", "Z")
    )
    names = []
    lines = 0
    rdf_type = "http://www.w3.org/1999/02/22-rdf-syntax-ns#type"
    integer = "http://www.w3.org/2001/XMLSchema#integer"

    with path.open("w", encoding="utf-8", newline="") as output:

        def emit(subject, predicate, value):
            nonlocal lines
            output.write(f"<{subject}> <{predicate}> {value} .\n")
            lines += 1

        def text(subject, predicate, value):
            emit(subject, predicate, nq_text(value))

        def iri(subject, predicate, value):
            emit(subject, predicate, f"<{value}>")

        def integer_value(subject, predicate, value):
            emit(subject, predicate, f'"{value}"^^<{integer}>')

        for index in range(start, state["vocabularies"]):
            name = f"Load{run_id}S{index:04d}"
            names.append(name)
            vocabulary = f"urn:vm:vocabulary:{name}"
            iri(vocabulary, rdf_type, "urn:vm:Vocabulary")
            text(vocabulary, "urn:vm:name", name)
            text(vocabulary, "urn:vm:nameKey", name.lower())
            text(vocabulary, "urn:vm:status", "ACTIVE")
            integer_value(vocabulary, "urn:vm:latestVersion", versions)
            integer_value(vocabulary, "urn:vm:latestActiveVersion", versions)
            text(vocabulary, "urn:vm:createdBy", "ga-admin@example.com")
            text(vocabulary, "urn:vm:creationDate", created)
            text(vocabulary, "urn:vm:lastUpdateDate", created)
            text(vocabulary, "urn:vm:referenceKey", f"internal:{name}")
            for version in range(1, versions + 1):
                tag = f"S{index:04d}V{version}"
                subject = f"urn:vm:version:{name}:{version}"
                receipt = f"{run_id}-{tag}"
                guard = f"urn:vm:receipt:{receipt}"
                content = turtle(name, tag, 10240)
                iri(subject, rdf_type, "urn:vm:Version")
                text(subject, "urn:vm:vocabularyName", name)
                integer_value(subject, "urn:vm:version", version)
                text(subject, "urn:vm:description", f"Seed {version}")
                text(subject, "urn:vm:changelog", f"Seed version {version}.")
                text(subject, "urn:vm:status", "ACTIVE" if version == versions else "DEPRECATED")
                text(subject, "urn:vm:createdBy", "ga-admin@example.com")
                text(subject, "urn:vm:creationDate", created)
                text(subject, "urn:vm:lastUpdateDate", created)
                text(subject, "urn:vm:content", content.decode())
                text(subject, "urn:vm:contentSha256", hashlib.sha256(content).hexdigest())
                text(subject, "urn:vm:referenceKey", f"internal:{name}/versions/{version}")
                text(subject, "urn:vm:writeReceipt", receipt)
                iri(guard, rdf_type, "urn:vm:WriteReceipt")
                text(guard, "urn:vm:requestId", receipt)
                text(guard, "urn:vm:vocabularyName", name)
                text(guard, "urn:vm:creationDate", created)
    return names, lines


def post_nq(dataset, path):
    container = fuseki.store_container()
    container_path = f"/tmp/load-seed-{uuid.uuid4().hex}.nq"
    try:
        result = fuseki.run(
            ["docker", "cp", str(path), f"{container}:{container_path}"], timeout=600
        )
        if result.returncode:
            raise RuntimeError(result.stderr.strip())
        fuseki.admin(
            "--header=Content-Type: application/n-quads",
            f"--post-file={container_path}",
            fuseki.url(f"/{dataset}/data"),
            timeout=1800,
        )
    finally:
        fuseki.exec_store("rm", "-f", container_path, check=False)


def generated_triple_count(state, start):
    run_id = state["runId"]
    suffix = f"S{start:04d}"
    ranges = [
        (f"urn:vm:vocabulary:Load{run_id}{suffix}", f"urn:vm:vocabulary:Load{run_id}T"),
        (f"urn:vm:version:Load{run_id}{suffix}", f"urn:vm:version:Load{run_id}T"),
        (f"urn:vm:receipt:{run_id}-{suffix}", f"urn:vm:receipt:{run_id}-T"),
    ]
    parts = [
        f'{{ ?s ?p ?o . FILTER(STR(?s) >= "{lower}" && STR(?s) < "{upper}") }}'
        for lower, upper in ranges
    ]
    query = f"SELECT (COUNT(*) AS ?count) WHERE {{ {' UNION '.join(parts)} }}"
    from urllib.parse import urlencode

    response = json.loads(fuseki.get("/vocabulary/query?" + urlencode({"query": query})))
    return int(response["results"]["bindings"][0]["count"]["value"])


def append_bulk(args, state):
    start = state["nextIndex"]
    if start >= args.vocabularies:
        return
    path = args.state.with_suffix(".nq")
    names, lines = write_bulk_records(state, start, path)
    print(f"Appending {len(names)} vocabularies and {lines} triples", flush=True)
    post_nq("vocabulary", path)
    generated = generated_triple_count(state, start)
    if generated < lines:
        raise RuntimeError(f"Generated subject count {generated}; expected at least {lines}")
    state["names"].extend(names)
    state["nextIndex"] = args.vocabularies
    state["bulkAppendedTriples"] = state.get("bulkAppendedTriples", 0) + lines
    save_json(args.state, state)
    path.unlink()
    print(f"Bulk seed complete at {state['nextIndex']} vocabularies", flush=True)


def seed(args, tokens):
    if args.state.exists():
        state = json.loads(args.state.read_text(encoding="utf-8"))
        if state["vocabularies"] != args.vocabularies or state["versions"] != args.versions:
            raise ValueError("The state file has a different seed shape")
        print(f"Resuming seed at {state['nextIndex']} of {args.vocabularies}", flush=True)
    else:
        state = {
            "runId": uuid.uuid4().hex[:12],
            "vocabularies": args.vocabularies,
            "versions": args.versions,
            "names": [],
            "nextIndex": 0,
            "totalBeforeSeed": total_vocabularies(tokens),
        }
    if args.bulk_seed:
        append_bulk(args, state)
    else:
        run_id = state["runId"]
        with ThreadPoolExecutor(max_workers=4) as pool:
            while state["nextIndex"] < args.vocabularies:
                start = state["nextIndex"]
                indexes = list(range(start, min(start + 4, args.vocabularies)))
                futures = [
                    pool.submit(seed_vocabulary, index, run_id, args.versions, tokens)
                    for index in indexes
                ]
                for future in futures:
                    state["names"].append(future.result())
                state["nextIndex"] += len(indexes)
                save_json(args.state, state)
                if state["nextIndex"] % 50 < 4 or state["nextIndex"] == args.vocabularies:
                    print(f"Seeded {state['nextIndex']} of {args.vocabularies}", flush=True)
    state["totalAfterSeed"] = total_vocabularies(tokens)
    save_json(args.state, state)
    return state


def percentile(values, percentile_value):
    ordered = sorted(values)
    return ordered[max(0, math.ceil(percentile_value * len(ordered)) - 1)]


def summarize(records, read_elapsed, write_elapsed):
    result = {}
    for operation in sorted({record["operation"] for record in records}):
        selected = [record for record in records if record["operation"] == operation]
        latencies = [record["seconds"] for record in selected]
        errors = [record for record in selected if not record["ok"]]
        elapsed = write_elapsed if operation in {"create", "newVersion"} else read_elapsed
        result[operation] = {
            "count": len(selected),
            "errors": len(errors),
            "errorRate": len(errors) / len(selected),
            "achievedPerSecond": len(selected) / elapsed,
            "p50Ms": round(percentile(latencies, 0.50) * 1000, 3),
            "p95Ms": round(percentile(latencies, 0.95) * 1000, 3),
            "p99Ms": round(percentile(latencies, 0.99) * 1000, 3),
            "meanMs": round(sum(latencies) / len(latencies) * 1000, 3),
            "maxMs": round(max(latencies) * 1000, 3),
            "errorSamples": [record["error"] for record in errors[:10]],
        }
    return result


def wait_until(value):
    remaining = value - time.monotonic()
    if remaining > 0:
        time.sleep(remaining)


def measure(args, state, tokens):
    names = state["names"]
    run_id = state["runId"]
    attempt = uuid.uuid4().hex[:8]
    warm_name = f"Load{run_id}Warm{attempt}"
    require(upload(tokens, warm_name, "Warm1", 10240, "create", "Warm up"))
    require(upload(tokens, warm_name, "Warm2", 10240, "newVersion", "Warm up"))
    for index, operation in enumerate(("list", "details", "versions", "search", "download")):
        require(read(tokens, operation, names, index))

    records = []
    lock = threading.Lock()

    def emit(record):
        with lock:
            records.append(record)

    start = time.monotonic() + 2
    wall_start = time.time() + 2
    readers = []

    def read_worker(operation, interval, count, worker):
        wait_until(start)
        for index in range(count):
            wait_until(start + index * interval)
            emit(read(tokens, operation, names, worker * 1000 + index))

    for worker in range(args.users):
        operation = ("list", "details", "versions", "download")[worker % 4]
        count = int(args.duration / 2)
        readers.append(threading.Thread(target=read_worker, args=(operation, 2, count, worker)))
    for worker in range(args.consumers):
        count = int(args.duration)
        readers.append(threading.Thread(target=read_worker, args=("search", 1, count, 100 + worker)))
    for reader in readers:
        reader.start()

    write_threads = []
    write_count = int(args.duration * args.write_rate)

    def write_one(index):
        operation = "create" if index % 2 == 0 else "newVersion"
        name = f"Load{run_id}W{attempt}{index:03d}" if operation == "create" else names[(index // 2) % len(names)]
        size = (10240, 131072, 1048576)[(index // 2) % 3]
        emit(upload(tokens, name, f"W{attempt}{index:03d}", size, operation, f"Measured {index}"))

    def writer():
        for index in range(write_count):
            wait_until(start + index / args.write_rate)
            thread = threading.Thread(target=write_one, args=(index,))
            thread.start()
            write_threads.append(thread)
            if index % 30 == 29:
                print(f"Offered {index + 1} of {write_count} writes", flush=True)

    writer_thread = threading.Thread(target=writer)
    writer_thread.start()
    writer_thread.join()
    for reader in readers:
        reader.join()
    read_elapsed = max(args.duration, time.monotonic() - start)
    for thread in write_threads:
        thread.join()
    write_elapsed = max(args.duration, time.monotonic() - start)
    elapsed = max(read_elapsed, write_elapsed)

    five_mb = []
    five_name = f"Load{run_id}Five{attempt}"
    five_mb.append(upload(tokens, five_name, "Five1", 5242880, "create", "Five MB create"))
    five_mb.append(upload(tokens, five_name, "Five2", 5242880, "newVersion", "Five MB version"))

    operations = summarize(records, read_elapsed, write_elapsed)
    read_count = sum(value["count"] for key, value in operations.items() if key in {"list", "details", "versions", "search", "download"})
    write_count_actual = sum(value["count"] for key, value in operations.items() if key in {"create", "newVersion"})
    offered_reads = args.consumers * int(args.duration) + args.users * int(args.duration / 2)
    offered_read_rate = offered_reads / args.duration
    achieved_read_rate = read_count / read_elapsed
    achieved_write_rate = write_count_actual / write_elapsed
    errors = sum(value["errors"] for value in operations.values())
    read_pass = all(
        operations[name]["p95Ms"] <= 300 and operations[name]["errors"] == 0
        for name in ("list", "details", "versions", "search", "download")
    )
    write_pass = all(
        operations[name]["p95Ms"] <= 3000 and operations[name]["errors"] == 0
        for name in ("create", "newVersion")
    )
    throughput_pass = (
        achieved_read_rate >= offered_read_rate * 0.95
        and achieved_write_rate >= args.write_rate * 0.95
        and errors == 0
    )
    five_mb_pass = all(record["ok"] and record["seconds"] <= 30 for record in five_mb)
    full_shape_pass = not args.require_full or (
        args.vocabularies == 1000
        and args.versions == 20
        and args.users == 20
        and args.consumers == 10
        and args.duration == 300
        and args.write_rate == 1
    )
    store_size_pass = not args.require_full or state.get("totalAfterSeed", 0) >= 1500
    evidence = {
        "result": "PASS" if read_pass and write_pass and throughput_pass and five_mb_pass and full_shape_pass and store_size_pass else "FAIL",
        "measurementAttempt": attempt,
        "startedAt": datetime.fromtimestamp(wall_start, timezone.utc).isoformat().replace("+00:00", "Z"),
        "finishedAt": datetime.now(timezone.utc).isoformat().replace("+00:00", "Z"),
        "configuration": {
            "seedVocabularies": args.vocabularies,
            "versionsPerVocabulary": args.versions,
            "seedFileBytes": 10240,
            "governanceUsers": args.users,
            "searchConsumers": args.consumers,
            "durationSeconds": args.duration,
            "offeredReadsPerSecond": offered_read_rate,
            "offeredWritesPerSecond": args.write_rate,
            "writeFileBytes": [10240, 131072, 1048576],
            "backendReplicas": 2,
            "backendCpuEach": 2,
            "backendMemoryEach": "1.5 GB",
            "storeCpu": 2,
            "storeMemory": "2 GB",
        },
        "seed": {
            "runId": run_id,
            "completedVocabularies": len(names),
            "completedVersions": len(names) * args.versions,
            "totalBeforeSeed": state.get("totalBeforeSeed"),
            "totalAfterSeed": state.get("totalAfterSeed"),
            "firstName": names[0],
            "lastName": names[-1],
        },
        "elapsedSeconds": round(elapsed, 3),
        "readElapsedSeconds": round(read_elapsed, 3),
        "writeElapsedSeconds": round(write_elapsed, 3),
        "offeredReads": offered_reads,
        "achievedReadsPerSecond": round(achieved_read_rate, 3),
        "achievedWritesPerSecond": round(achieved_write_rate, 3),
        "operations": operations,
        "checks": {
            "readP95AtMost300Ms": read_pass,
            "writeP95AtMost3000Ms": write_pass,
            "throughputAtLeast95PercentAndNoErrors": throughput_pass,
            "fiveMbWritesAtMost30Seconds": five_mb_pass,
            "requiredFullShape": full_shape_pass,
            "storeSizeAtLeast1500": store_size_pass,
        },
        "fiveMb": [
            {
                "operation": record["operation"],
                "seconds": round(record["seconds"], 3),
                "status": record["status"],
                "ok": record["ok"],
                "error": record["error"],
            }
            for record in five_mb
        ],
    }
    save_json(args.output, evidence)
    print(json.dumps(evidence, indent=2), flush=True)
    return evidence["result"] == "PASS"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--state", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--vocabularies", type=int, default=1000)
    parser.add_argument("--versions", type=int, default=20)
    parser.add_argument("--users", type=int, default=20)
    parser.add_argument("--consumers", type=int, default=10)
    parser.add_argument("--duration", type=float, default=300)
    parser.add_argument("--write-rate", type=float, default=1)
    parser.add_argument("--require-full", action="store_true")
    parser.add_argument("--bulk-seed", action="store_true")
    args = parser.parse_args()
    if args.vocabularies < 1 or args.versions < 1 or args.users < 4 or args.consumers < 1:
        parser.error("Seed counts must be positive, with at least four users and one consumer")
    if args.duration < 2 or args.write_rate <= 0:
        parser.error("Duration must be at least 2 seconds and write rate must be positive")
    tokens = Tokens()
    wait_ready(tokens)
    state = seed(args, tokens)
    if not measure(args, state, tokens):
        raise SystemExit(1)


if __name__ == "__main__":
    main()
