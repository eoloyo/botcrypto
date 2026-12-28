import json
import os
import sys
import threading
import time
import uuid
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from locust import HttpUser, LoadTestShape, events, task
import requests

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "features"))
from support.api_client import jwt_claims, padded_turtle, valid_turtle


API_URL = os.environ.get("API_URL", "http://127.0.0.1:8196/v1").rstrip("/") + "/"
TOKEN_URL = os.environ.get("TOKEN_URL", "http://127.0.0.1:8193/realms/simpl/protocol/openid-connect/token")
TOKEN_CLIENT = os.environ.get("TOKEN_CLIENT", "vocabulary-tests")
USERNAME = os.environ.get("ADMIN_USERNAME", "ga-admin")
PASSWORD = os.environ.get("TEST_PASSWORD", "Password1!")
RUN_ID = uuid.uuid4().hex[:12]
PROFILE = os.environ.get("LOAD_PROFILE", "throughput")
REPORT_PATH = Path(os.environ.get("LOAD_REPORT", "reports/load-profile.json"))
WARMUP = float(os.environ.get("LOAD_WARMUP_SECONDS", "60"))
DURATION = float(os.environ.get("LOAD_DURATION_SECONDS", "300"))
LARGE_DURATION = float(os.environ.get("LOAD_LARGE_DURATION_SECONDS", "60"))
SEED_VOCABULARIES = int(os.environ.get("LOAD_SEED_VOCABULARIES", "1000"))
SEED_VERSIONS = int(os.environ.get("LOAD_SEED_VERSIONS", "20"))
READ_RATE = float(os.environ.get("LOAD_READS_PER_SECOND", "20"))
WRITE_RATE = float(os.environ.get("LOAD_WRITES_PER_SECOND", "1"))
READ_USERS = 19
WRITE_USERS = 1
STATE = {}
STATE_LOCK = threading.Lock()
THREAD_LOCAL = threading.local()

READ_OPERATIONS = {
    "GET /vocabularies",
    "GET /vocabularies/{vocabularyName}",
    "GET /vocabularies/{vocabularyName}/versions",
    "GET /vocabularies/{vocabularyName}/versions/{version}",
    "POST /vocabularies/searches",
    "GET /content/{vocabularyName}",
    "GET /content/{vocabularyName}/versions/{version}",
    "GET /external-vocabularies",
    "GET /external-vocabularies/{name}",
    "GET /external-vocabularies/{name}/content",
    "POST /external-vocabulary/searches",
    "POST /external-vocabularies/content",
}
WRITE_OPERATIONS = {
    "POST /vocabularies",
    "POST /vocabularies/{vocabularyName}/versions",
    "POST /vocabularies (5 MB)",
    "POST /vocabularies/{vocabularyName}/versions (5 MB)",
}
ALL_OPERATIONS = READ_OPERATIONS | WRITE_OPERATIONS


class TokenProvider:
    def __init__(self):
        self.lock = threading.Lock()
        self.token = None
        self.expiry = 0

    def get(self):
        with self.lock:
            if self.token and time.time() + 5 < self.expiry:
                return self.token
            response = requests.post(
                TOKEN_URL,
                data={
                    "grant_type": "password",
                    "client_id": TOKEN_CLIENT,
                    "username": USERNAME,
                    "password": PASSWORD,
                    "scope": "openid",
                },
                headers={"Accept": "application/json"},
                timeout=20,
            )
            response.raise_for_status()
            self.token = response.json()["access_token"]
            self.expiry = float(jwt_claims(self.token).get("exp", time.time() + 300))
            return self.token


TOKENS = TokenProvider()


def session():
    if not hasattr(THREAD_LOCAL, "session"):
        THREAD_LOCAL.session = requests.Session()
    return THREAD_LOCAL.session


def direct_request(method, path, expected, **kwargs):
    headers = kwargs.pop("headers", {})
    headers["Authorization"] = f"Bearer {TOKENS.get()}"
    response = session().request(method, API_URL + path.lstrip("/"), headers=headers, timeout=120, **kwargs)
    if response.status_code != expected:
        raise RuntimeError(f"Setup {method} {path}: {response.status_code} {response.text[:500]}")
    return response


def content(label, size=10240):
    return padded_turtle(valid_turtle(label), size)


def create_seeded_vocabulary(name, versions):
    direct_request(
        "POST",
        "/vocabularies",
        201,
        data={"name": name, "description": f"Load seed {name}", "changelog": "Initial version."},
        files={"vocabularyFile": ("vocabulary.ttl", content(name + "-1"), "text/turtle")},
    )
    for version in range(2, versions + 1):
        direct_request(
            "POST",
            f"/vocabularies/{name}/versions",
            201,
            data={"description": f"Load seed {name} version {version}", "changelog": f"Version {version}"},
            files={"vocabularyFile": ("vocabulary.ttl", content(f"{name}-{version}"), "text/turtle")},
        )


def ensure_state():
    with STATE_LOCK:
        if STATE.get("ready"):
            return
        base = f"Load{RUN_ID}Base"
        create_seeded_vocabulary(base, SEED_VERSIONS)
        STATE["base"] = base
        if PROFILE != "large":
            external = f"Load{RUN_ID}External"
            namespace = f"https://example.org/load/{RUN_ID}/"
            direct_request(
                "POST",
                "/external-vocabularies",
                201,
                data={"name": external, "namespaceUri": namespace, "description": "Load external vocabulary"},
                files={"vocabularyFile": ("external.ttl", content(external), "text/turtle")},
            )
            STATE.update({"external": external, "namespace": namespace})
        remaining = 0 if PROFILE == "large" else max(0, SEED_VOCABULARIES - 1)
        if remaining:
            names = [f"Load{RUN_ID}{index:04d}" for index in range(1, remaining + 1)]
            with ThreadPoolExecutor(max_workers=4) as executor:
                list(executor.map(lambda item: create_seeded_vocabulary(item, SEED_VERSIONS), names))
        STATE["ready"] = True


@events.init.add_listener
def initialise(environment, **kwargs):
    ensure_state()


class ApiUser(HttpUser):
    host = API_URL
    abstract = True

    def auth_headers(self):
        return {"Authorization": f"Bearer {TOKENS.get()}", "Accept": "*/*"}

    def call(self, method, path, operation, expected=200, **kwargs):
        with self.client.request(
            method,
            path.lstrip("/"),
            name=operation,
            headers=self.auth_headers(),
            catch_response=True,
            **kwargs,
        ) as response:
            if response.status_code == expected:
                response.success()
            else:
                response.failure(f"Expected {expected}, got {response.status_code}: {response.text[:300]}")


class ScheduledUser(ApiUser):
    abstract = True
    interval = 1.0

    def on_start(self):
        self.next_slot = time.monotonic()

    def wait_time(self):
        return max(0, self.next_slot - time.monotonic())

    def slot(self):
        now = time.monotonic()
        if self.next_slot < now:
            self.next_slot = now
        self.next_slot += self.interval


class ReadUser(ScheduledUser):
    fixed_count = READ_USERS
    interval = READ_USERS / READ_RATE if READ_RATE else 1.0

    @task(2)
    def list_vocabularies(self):
        self.slot()
        self.call("GET", "/vocabularies?pageSize=100", "GET /vocabularies")

    @task(2)
    def vocabulary_details(self):
        self.slot()
        self.call("GET", f"/vocabularies/{STATE['base']}", "GET /vocabularies/{vocabularyName}")

    @task(1)
    def version_history(self):
        self.slot()
        self.call("GET", f"/vocabularies/{STATE['base']}/versions?pageSize=100", "GET /vocabularies/{vocabularyName}/versions")

    @task(1)
    def version_details(self):
        self.slot()
        self.call("GET", f"/vocabularies/{STATE['base']}/versions/1", "GET /vocabularies/{vocabularyName}/versions/{version}")

    @task(2)
    def internal_search(self):
        self.slot()
        items = [{"name": STATE["base"], "version": version} for version in range(1, SEED_VERSIONS + 1)]
        self.call("POST", "/vocabularies/searches", "POST /vocabularies/searches", json={"items": items})

    @task(2)
    def download_latest(self):
        self.slot()
        self.call("GET", f"/content/{STATE['base']}", "GET /content/{vocabularyName}")

    @task(1)
    def download_version(self):
        self.slot()
        self.call("GET", f"/content/{STATE['base']}/versions/1", "GET /content/{vocabularyName}/versions/{version}")

    @task(1)
    def list_external(self):
        self.slot()
        self.call("GET", "/external-vocabularies?pageSize=100", "GET /external-vocabularies")

    @task(1)
    def external_details(self):
        self.slot()
        self.call("GET", f"/external-vocabularies/{STATE['external']}", "GET /external-vocabularies/{name}")

    @task(1)
    def download_external(self):
        self.slot()
        self.call("GET", f"/external-vocabularies/{STATE['external']}/content", "GET /external-vocabularies/{name}/content")

    @task(1)
    def external_search(self):
        self.slot()
        self.call("POST", "/external-vocabulary/searches", "POST /external-vocabulary/searches", json={"namespaceUris": [STATE["namespace"]]})

    @task(1)
    def external_content(self):
        self.slot()
        self.call("POST", "/external-vocabularies/content", "POST /external-vocabularies/content", json={"namespaceUri": STATE["namespace"]})


class WriteUser(ScheduledUser):
    fixed_count = WRITE_USERS
    interval = WRITE_USERS / WRITE_RATE if WRITE_RATE else 1.0

    @task(1)
    def create_vocabulary(self):
        self.slot()
        name = f"Write{uuid.uuid4().hex[:20]}"
        self.call(
            "POST",
            "/vocabularies",
            "POST /vocabularies",
            expected=201,
            data={"name": name, "description": "Load write", "changelog": "Initial version."},
            files={"vocabularyFile": ("vocabulary.ttl", content(name), "text/turtle")},
        )

    @task(1)
    def create_version(self):
        self.slot()
        marker = uuid.uuid4().hex
        self.call(
            "POST",
            f"/vocabularies/{STATE['base']}/versions",
            "POST /vocabularies/{vocabularyName}/versions",
            expected=201,
            data={"description": f"Load write {marker}", "changelog": marker},
            files={"vocabularyFile": ("vocabulary.ttl", content(marker), "text/turtle")},
        )


class LargeUser(ApiUser):
    fixed_count = 1
    wait_time = 1

    @task(1)
    def create_large_vocabulary(self):
        name = f"Large{uuid.uuid4().hex[:20]}"
        self.call(
            "POST",
            "/vocabularies",
            "POST /vocabularies (5 MB)",
            expected=201,
            data={"name": name, "description": "Large load write", "changelog": "Initial version."},
            files={"vocabularyFile": ("large.ttl", content(name, 5 * 1024 * 1024), "text/turtle")},
        )

    @task(1)
    def create_large_version(self):
        marker = uuid.uuid4().hex
        self.call(
            "POST",
            f"/vocabularies/{STATE['base']}/versions",
            "POST /vocabularies/{vocabularyName}/versions (5 MB)",
            expected=201,
            data={"description": f"Large load write {marker}", "changelog": marker},
            files={"vocabularyFile": ("large.ttl", content(marker, 5 * 1024 * 1024), "text/turtle")},
        )


class ThroughputShape:
    def __init__(self):
        self.started = time.time()
        self.reset = False

    def tick(self):
        elapsed = time.time() - self.started
        if elapsed >= WARMUP + DURATION:
            STATE["profile_completed"] = True
            return None
        if elapsed >= WARMUP and not self.reset:
            self.runner.stats.reset_all()
            self.runner.exceptions = {}
            self.reset = True
        return READ_USERS + WRITE_USERS, READ_USERS + WRITE_USERS, [ReadUser, WriteUser]


class LargeShape:
    def __init__(self):
        self.started = time.time()
        self.reset = False

    def tick(self):
        elapsed = time.time() - self.started
        if elapsed >= LARGE_DURATION:
            STATE["profile_completed"] = True
            return None
        if not self.reset:
            self.runner.stats.reset_all()
            self.runner.exceptions = {}
            self.reset = True
        return 1, 1, [LargeUser]


class SelectedShape(LoadTestShape):
    def __init__(self):
        super().__init__()
        self.delegate = None
        STATE.pop("profile_completed", None)

    def tick(self):
        if self.delegate is None:
            self.delegate = LargeShape() if PROFILE == "large" else ThroughputShape()
        self.delegate.runner = self.runner
        return self.delegate.tick()


def operation_kind(operation):
    return "write" if operation in WRITE_OPERATIONS else "read"


def target_for(operation):
    if operation.endswith("(5 MB)"):
        return 30000
    if operation_kind(operation) == "write":
        return 3000
    return 300


@events.quitting.add_listener
def write_report(environment, **kwargs):
    stats = environment.runner.stats
    duration = max(0.001, time.time() - stats.total.start_time)
    entries = {entry.name: entry for entry in stats.entries.values()}
    operations = {}
    for operation in sorted(ALL_OPERATIONS):
        entry = entries.get(operation)
        requests_count = entry.num_requests if entry else 0
        failures = entry.num_failures if entry else 0
        target = target_for(operation)
        p50 = entry.get_response_time_percentile(0.50) if entry and requests_count else None
        p95 = entry.get_response_time_percentile(0.95) if entry and requests_count else None
        p99 = entry.get_response_time_percentile(0.99) if entry and requests_count else None
        error_rate = failures / requests_count if requests_count else 1.0
        operations[operation] = {
            "kind": operation_kind(operation),
            "requests": requests_count,
            "failures": failures,
            "requests_per_second": requests_count / duration,
            "error_rate": error_rate,
            "p50_ms": p50,
            "p95_ms": p95,
            "p99_ms": p99,
            "target_p95_ms": target,
            "target_met": bool(requests_count and not failures and p95 is not None and p95 <= target),
        }
    achieved = {
        kind: sum(item["requests"] for item in operations.values() if item["kind"] == kind) / duration
        for kind in ("read", "write")
    }
    offered = {"read": READ_RATE, "write": WRITE_RATE} if PROFILE == "throughput" else {"read": 0, "write": 0}
    rate_met = all(achieved[kind] >= offered[kind] * 0.95 for kind in ("read", "write") if offered[kind])
    relevant = [item for name, item in operations.items() if (PROFILE == "large") == name.endswith("(5 MB)")]
    full_duration = bool(STATE.get("profile_completed"))
    report = {
        "profile": PROFILE,
        "duration_seconds": duration,
        "full_duration_met": full_duration,
        "concurrent_users": 1 if PROFILE == "large" else READ_USERS + WRITE_USERS,
        "offered_requests_per_second": offered,
        "achieved_requests_per_second": achieved,
        "offered_rate_met": rate_met,
        "operations": {name: item for name, item in operations.items() if (PROFILE == "large") == name.endswith("(5 MB)")},
        "targets_met": full_duration and rate_met and all(item["target_met"] for item in relevant),
    }
    REPORT_PATH.parent.mkdir(parents=True, exist_ok=True)
    REPORT_PATH.write_text(json.dumps(report, indent=2, sort_keys=True) + "\n")
