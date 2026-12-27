import base64
import json
import os
import time
import uuid

import requests

API_URL = os.environ.get("API_URL", "http://localhost:8196/v1").rstrip("/")
TOKEN_URL = os.environ.get(
    "TOKEN_URL", "http://localhost:8193/realms/simpl/protocol/openid-connect/token"
)
TOKEN_CLIENT = os.environ.get("TOKEN_CLIENT", "vocabulary-tests")
USER_ADMIN = os.environ.get("USER_ADMIN", "ga-admin")
PASSWORD = os.environ.get("PASSWORD", "Password1!")
REPORT_PATH = os.environ.get("LOAD_5MB_REPORT", "reports/load_5mb.json")
LIMIT_BYTES = int(os.environ.get("LOAD_5MB_BYTES", "5242880"))
ITERATIONS = int(os.environ.get("LOAD_5MB_ITERATIONS", "20"))
WARMUP_ITERATIONS = int(os.environ.get("LOAD_5MB_WARMUP_ITERATIONS", "1"))


def fetch_token():
    resp = requests.post(
        TOKEN_URL,
        data={
            "grant_type": "password",
            "client_id": TOKEN_CLIENT,
            "username": USER_ADMIN,
            "password": PASSWORD,
            "scope": "openid",
        },
        timeout=20,
    )
    resp.raise_for_status()
    token = resp.json()["access_token"]
    try:
        payload = token.split(".")[1]
        payload += "=" * (-len(payload) % 4)
        exp = float(json.loads(base64.urlsafe_b64decode(payload.encode("ascii"))).get("exp", 0))
    except Exception:
        exp = 0.0
    return token, exp


def turtle_bytes(size, tag):
    base = (
        b'@prefix skos: <http://www.w3.org/2004/02/skos/core#> .\n'
        b'@prefix ex: <https://example.org/large#> .\n'
        b'ex:Concept a skos:Concept ;\n'
        b'    skos:prefLabel "Large"@en .\n'
    )
    tag_line = ("# %s\n" % tag).encode("utf-8")
    if size <= len(base) + len(tag_line) + 1:
        return (tag_line + base)[:size]
    pad = size - len(base) - len(tag_line) - 1
    return tag_line + b"#" + (b"x" * pad) + b"\n" + base


def p95(values):
    if not values:
        return None
    ordered = sorted(values)
    index = max(0, int((95 * len(ordered) + 99) // 100) - 1)
    return ordered[min(index, len(ordered) - 1)]


def run_iteration(index, token, exp, measure, measurements):
    if exp and exp < time.time() + 30:
        token, exp = fetch_token()
    headers = {"Authorization": "Bearer " + token}
    suffix = uuid.uuid4().hex[:10].upper()
    name = ("LargeLoad" + suffix)[:64]
    file_bytes = turtle_bytes(LIMIT_BYTES, "large-%s" % suffix)
    files = [
        ("name", (None, name)),
        ("description", (None, "5 MB limit write %d" % index)),
        ("changelog", (None, "Initial version.")),
        ("vocabularyFile", ("vocab.ttl", file_bytes, "text/turtle")),
    ]
    started = time.monotonic()
    resp = requests.post(API_URL + "/vocabularies", headers=headers, files=files, timeout=120)
    elapsed = time.monotonic() - started
    if measure:
        measurements.append(
            {
                "operation": "POST /vocabularies",
                "status": resp.status_code,
                "seconds": round(elapsed, 3),
                "within_30s": elapsed <= 30.0 and resp.status_code == 201,
                "detail": resp.text[:200] if resp.status_code != 201 else "",
            }
        )
    if resp.status_code != 201:
        return token, exp
    files = [
        ("description", (None, "5 MB limit new version %d" % index)),
        ("changelog", (None, "Large change %d" % index)),
        ("vocabularyFile", ("vocab.ttl", file_bytes + ("\n# %s\n" % (suffix + "v2")).encode(), "text/turtle")),
    ]
    started = time.monotonic()
    resp = requests.post(
        API_URL + "/vocabularies/%s/versions" % name, headers=headers, files=files, timeout=120
    )
    elapsed = time.monotonic() - started
    if measure:
        measurements.append(
            {
                "operation": "POST /vocabularies/{vocabularyName}/versions",
                "status": resp.status_code,
                "seconds": round(elapsed, 3),
                "within_30s": elapsed <= 30.0 and resp.status_code == 201,
                "detail": resp.text[:200] if resp.status_code != 201 else "",
            }
        )
    return token, exp


def main():
    token, exp = fetch_token()
    measurements = []
    total = WARMUP_ITERATIONS + ITERATIONS
    for index in range(total):
        token, exp = run_iteration(index, token, exp, index >= WARMUP_ITERATIONS, measurements)
    by_operation = {}
    for operation in ("POST /vocabularies", "POST /vocabularies/{vocabularyName}/versions"):
        values = [m["seconds"] for m in measurements if m["operation"] == operation and m["status"] == 201]
        by_operation[operation] = p95(values)
    report = {
        "harness": "requests",
        "file_bytes": LIMIT_BYTES,
        "iterations": ITERATIONS,
        "warmup_iterations": WARMUP_ITERATIONS,
        "limit_seconds": 30.0,
        "measurements": measurements,
        "p95_seconds": by_operation,
        "all_within_target": bool(measurements) and all(m["within_30s"] for m in measurements),
    }
    path = os.path.abspath(REPORT_PATH)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as handle:
        json.dump(report, handle, indent=2, sort_keys=True)
        handle.write("\n")


if __name__ == "__main__":
    main()
