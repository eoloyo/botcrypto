#!/usr/bin/env python3
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import time

import fuseki


def digest(path):
    value = hashlib.sha256()
    with path.open("rb") as source:
        for block in iter(lambda: source.read(1024 * 1024), b""):
            value.update(block)
    return value.hexdigest()


def swap(container, candidate, old):
    script = (
        'set -eu; base=/fuseki-base/databases; '
        'mv "$base/vocabulary" "$base/$2"; '
        'if mv "$base/$1" "$base/vocabulary"; then exit 0; fi; '
        'mv "$base/$2" "$base/vocabulary"; exit 1'
    )
    result = fuseki.run(
        [
            "docker",
            "run",
            "--rm",
            "--volumes-from",
            container,
            "--entrypoint",
            "sh",
            fuseki.store_image(container),
            "-c",
            script,
            "sh",
            candidate,
            old,
        ],
        timeout=600,
    )
    if result.returncode:
        raise RuntimeError(result.stderr.strip() or result.stdout.strip())


def rollback(container, old, failed):
    script = (
        'set -eu; base=/fuseki-base/databases; '
        'if [ -d "$base/vocabulary" ]; then mv "$base/vocabulary" "$base/$2"; fi; '
        'if [ -d "$base/$1" ]; then mv "$base/$1" "$base/vocabulary"; fi'
    )
    result = fuseki.run(
        [
            "docker",
            "run",
            "--rm",
            "--volumes-from",
            container,
            "--entrypoint",
            "sh",
            fuseki.store_image(container),
            "-c",
            script,
            "sh",
            old,
            failed,
        ],
        timeout=600,
    )
    if result.returncode:
        raise RuntimeError(result.stderr.strip() or result.stdout.strip())


def store_java(container, main_class, *args):
    result = fuseki.run(
        [
            "docker",
            "run",
            "--rm",
            "--network",
            "none",
            "--hostname",
            "vocabulary-restore",
            "--add-host",
            "vocabulary-restore:127.0.0.1",
            "--user",
            "9008:0",
            "--memory",
            "1800m",
            "--volumes-from",
            container,
            "--entrypoint",
            "java",
            fuseki.store_image(container),
            "-Xmx1536m",
            "-cp",
            "/jena-fuseki/fuseki-server.jar",
            main_class,
            *args,
        ],
        timeout=600,
    )
    if result.returncode:
        detail = (result.stderr + result.stdout).strip()
        raise RuntimeError(detail or f"{main_class} exited with {result.returncode}")
    return result


def candidate_count(container, directory):
    query = "SELECT (COUNT(*) AS ?count) WHERE { { ?s ?p ?o } UNION { GRAPH ?g { ?s ?p ?o } } }"
    query_file = f"{directory}.rq"
    fuseki.exec_store("sh", "-c", 'printf "%s" "$1" > "$2"', "sh", query, query_file)
    try:
        result = store_java(
            container,
            "tdb2.tdbquery",
            f"--loc={directory}",
            "--results=JSON",
            f"--file={query_file}",
        )
        return int(json.loads(result.stdout)["results"]["bindings"][0]["count"]["value"])
    finally:
        fuseki.exec_store("rm", "-f", query_file)


def restart_stack(store_stopped):
    if store_stopped:
        fuseki.compose("start", "store")
        fuseki.wait_store()
    fuseki.compose("start", "backend")
    subprocess.run(["bash", str(fuseki.ROOT / "stack.sh"), "up"], check=True)


def restore(backup):
    backup = backup.resolve()
    manifest_path = backup.with_name(backup.name + ".json")
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    expected = int(manifest["quadCount"])
    if digest(backup) != manifest["sha256"]:
        raise ValueError("The backup SHA-256 does not match its manifest")
    container = fuseki.store_container()
    suffix = f"{time.time_ns()}-{os.getpid()}"
    candidate = f"vocabulary-restore-{suffix}"
    old = f"vocabulary-before-restore-{suffix}"
    failed = f"vocabulary-failed-restore-{suffix}"
    base = "/fuseki-base/databases"
    candidate_directory = f"{base}/{candidate}"
    container_gz = f"{base}/{candidate}.nq.gz"
    container_nq = f"{base}/{candidate}.nq"
    started = time.monotonic()
    store_stopped = False
    swapped = False
    success = False
    restored_count = None
    fuseki.compose("stop", "backend")
    try:
        result = fuseki.run(["docker", "cp", str(backup), f"{container}:{container_gz}"])
        if result.returncode:
            raise RuntimeError(result.stderr.strip())
        result = fuseki.run(
            ["docker", "exec", "--user", "0", container, "chown", "9008:0", container_gz]
        )
        if result.returncode:
            raise RuntimeError(result.stderr.strip())
        fuseki.exec_store("sh", "-c", 'gzip -dc "$1" > "$2"', "sh", container_gz, container_nq)
        store_java(container, "tdb2.tdbloader", f"--loc={candidate_directory}", container_nq)
        restored_count = candidate_count(container, candidate_directory)
        if restored_count != expected:
            raise ValueError(f"Candidate has {restored_count} quads; manifest requires {expected}")
        fuseki.exec_store("rm", "-f", container_gz, container_nq)
        fuseki.compose("stop", "store")
        store_stopped = True
        swap(container, candidate, old)
        swapped = True
        fuseki.compose("start", "store")
        store_stopped = False
        fuseki.wait_store()
        restored_count = fuseki.dataset_count("vocabulary")
        if restored_count != expected:
            raise ValueError(f"Restored dataset has {restored_count} quads; expected {expected}")
        restart_stack(False)
        fuseki.exec_store("rm", "-rf", f"{base}/{old}")
        success = True
        print(
            json.dumps(
                {
                    "restored": "vocabulary",
                    "quadCount": restored_count,
                    "sha256": manifest["sha256"],
                    "elapsedSeconds": round(time.monotonic() - started, 3),
                    "backendsRestarted": True,
                    "candidateIsolated": True,
                }
            )
        )
    finally:
        if not success:
            try:
                if swapped:
                    if not store_stopped:
                        fuseki.compose("stop", "store")
                        store_stopped = True
                    rollback(container, old, failed)
                    swapped = False
                if store_stopped:
                    fuseki.compose("start", "store")
                    store_stopped = False
                    fuseki.wait_store()
                fuseki.exec_store("rm", "-rf", candidate_directory)
                fuseki.exec_store("rm", "-rf", f"{base}/{failed}")
                fuseki.exec_store("rm", "-f", container_gz, container_nq)
                restart_stack(False)
            except Exception as recovery_error:
                print(f"Restore recovery failed: {recovery_error}", file=sys.stderr)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("backup", type=Path)
    args = parser.parse_args()
    restore(args.backup)


if __name__ == "__main__":
    main()
