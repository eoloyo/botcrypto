#!/usr/bin/env python3
import json
import os
from pathlib import Path
import subprocess
import time
import uuid

import requests

ROOT = Path(__file__).resolve().parents[1]
API = os.environ.get("API_URL", "http://localhost:8196/v1").rstrip("/")
ORIGIN = os.environ.get("API_ORIGIN", "http://localhost:8196").rstrip("/")
TOKEN_URL = os.environ.get(
    "TOKEN_URL", "http://localhost:8193/realms/simpl/protocol/openid-connect/token"
)
COMPOSE = [
    "docker",
    "compose",
    "-p",
    "vm-factory-run14-ocmi1",
    "-f",
    str(ROOT / "compose.yaml"),
]


def token(user):
    response = requests.post(
        TOKEN_URL,
        data={
            "grant_type": "password",
            "client_id": os.environ.get("TOKEN_CLIENT", "vocabulary-tests"),
            "username": user,
            "password": "Password1!",
        },
        timeout=15,
    )
    response.raise_for_status()
    return response.json()["access_token"]


def expect(response, status):
    assert response.status_code == status, f"{response.status_code}: {response.text}"
    return response


def content(name, version):
    return (
        "@prefix skos: <http://www.w3.org/2004/02/skos/core#> .\n"
        f"<urn:smoke:{name}:{version}> a skos:Concept ; "
        f"skos:prefLabel \"Smoke {version}\"@en .\n"
    ).encode()


def create(base, headers, name, description):
    return requests.post(
        base + "/vocabularies",
        headers=headers,
        data={"name": name, "description": description, "changelog": "Initial version."},
        files={"vocabularyFile": (f"{name}.ttl", content(name, 1), "text/turtle")},
        timeout=30,
    )


def main():
    admin = token("ga-admin")
    viewer = token("ga-viewer")
    headers = {"Authorization": f"Bearer {admin}"}
    name = f"Smoke{int(time.time() * 1000)}{uuid.uuid4().hex[:6]}"
    created = expect(create(API, headers, name, "Smoke initial"), 201).json()
    assert created["version"] == 1
    updated = expect(
        requests.post(
            f"{API}/vocabularies/{name}/versions",
            headers=headers,
            data={"description": "Smoke updated", "changelog": "Smoke new version."},
            files={"vocabularyFile": (f"{name}.ttl", content(name, 2), "text/turtle")},
            timeout=30,
        ),
        201,
    ).json()
    assert updated["version"] == 2
    listed = expect(
        requests.get(
            f"{API}/vocabularies",
            headers=headers,
            params={"name": name, "pageSize": 100},
            timeout=15,
        ),
        200,
    ).json()
    assert any(item["name"] == name and item["version"] == 2 for item in listed["items"])
    downloaded = expect(
        requests.get(f"{API}/content/{name}", headers=headers, timeout=15), 200
    )
    assert downloaded.content == content(name, 2)
    assert downloaded.headers["Content-Type"] == "text/turtle"
    found = expect(
        requests.post(
            f"{API}/vocabularies/searches",
            headers=headers,
            json={"items": [{"name": name}, {"name": name, "version": 1}]},
            timeout=15,
        ),
        200,
    ).json()
    assert [item["version"] for item in found["items"]] == [2, 1]
    assert [item["latest"] for item in found["items"]] == [True, False]
    viewer_name = f"SmokeViewer{uuid.uuid4().hex[:12]}"
    expect(create(API, {"Authorization": f"Bearer {viewer}"}, viewer_name, "Denied"), 403)
    expect(requests.get(f"{API}/vocabularies", timeout=15), 401)
    expect(requests.get(f"{ORIGIN}/actuator/health", timeout=15), 404)
    containers = subprocess.run(
        [*COMPOSE, "ps", "-q", "backend"], text=True, capture_output=True, check=True
    ).stdout.splitlines()
    assert len(containers) == 2, containers
    for container in containers:
        inspected = subprocess.run(
            ["docker", "inspect", container], text=True, capture_output=True, check=True
        )
        bindings = json.loads(inspected.stdout)[0]["HostConfig"]["PortBindings"] or {}
        assert "8081/tcp" not in bindings
    metrics = subprocess.run(
        [
            "docker",
            "exec",
            containers[0],
            "curl",
            "-fsS",
            "http://127.0.0.1:8081/actuator/prometheus",
        ],
        text=True,
        capture_output=True,
        check=True,
    ).stdout
    assert "http_server_requests_seconds" in metrics
    assert "resilience4j_circuitbreaker_state" in metrics
    print(
        json.dumps(
            {
                "result": "PASS",
                "vocabulary": name,
                "versions": 2,
                "list": True,
                "download": True,
                "search": True,
                "viewerCreate": 403,
                "anonymous": 401,
                "actuatorThroughProxy": 404,
                "healthyBackends": 2,
                "managementPortPublished": False,
                "metricsReadInsideStack": True,
            }
        )
    )


if __name__ == "__main__":
    main()
