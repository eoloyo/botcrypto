import json
import os
import random
import time
import uuid
from itertools import count

import requests
from gevent.event import Event
from gevent.lock import Semaphore
from locust import HttpUser, constant_pacing, events, task
from locust import __version__ as LOCUST_VERSION

API_URL = os.environ.get("API_URL", "http://localhost:8196/v1").rstrip("/")
TOKEN_URL = os.environ.get(
    "TOKEN_URL", "http://localhost:8193/realms/simpl/protocol/openid-connect/token"
)
TOKEN_CLIENT = os.environ.get("TOKEN_CLIENT", "vocabulary-tests")
USER_ADMIN = os.environ.get("USER_ADMIN", "ga-admin")
PASSWORD = os.environ.get("PASSWORD", "Password1!")
REPORT_PATH = os.environ.get("LOAD_REPORT", "reports/load.json")
OFFERED_READS = float(os.environ.get("LOAD_READ_RATE", "20"))
OFFERED_WRITES = float(os.environ.get("LOAD_WRITE_RATE", "1"))
WRITE_FILE_BYTES = int(os.environ.get("LOAD_WRITE_FILE_BYTES", str(1024 * 1024)))
POOL_SIZE = int(os.environ.get("LOAD_POOL_SIZE", "20"))
POOL_FILE_BYTES = int(os.environ.get("LOAD_POOL_FILE_BYTES", "10240"))

OPERATIONS = {
    "GET /vocabularies": "read",
    "GET /vocabularies/{vocabularyName}": "read",
    "GET /vocabularies/{vocabularyName}/versions": "read",
    "GET /vocabularies/{vocabularyName}/versions/{version}": "read",
    "POST /vocabularies/searches": "read",
    "GET /content/{vocabularyName}/versions/{version}": "read",
    "GET /content/{vocabularyName}": "read",
    "GET /external-vocabularies": "read",
    "GET /external-vocabularies/{name}": "read",
    "GET /external-vocabularies/{name}/content": "read",
    "POST /external-vocabulary/searches": "read",
    "POST /external-vocabularies/content": "read",
    "POST /vocabularies": "write",
    "POST /vocabularies/{vocabularyName}/versions": "write",
}

TOKEN_LOCK = Semaphore()
TOKEN_STATE = {"token": None, "exp": 0.0}
POOL_LOCK = Semaphore()
POOL = []
EXTERNAL_POOL = []
EXTERNAL_NAMESPACES = []
POOL_READY = False
READY = Event()
COUNTER = count(1)
DURATION = 0.0
STARTED_AT = 0.0


def decode_exp(token):
    import base64

    try:
        payload = token.split(".")[1]
        payload += "=" * (-len(payload) % 4)
        data = json.loads(base64.urlsafe_b64decode(payload.encode("ascii")))
        return float(data.get("exp", 0))
    except Exception:
        return 0.0


def fetch_token():
    data = {
        "grant_type": "password",
        "client_id": TOKEN_CLIENT,
        "username": USER_ADMIN,
        "password": PASSWORD,
        "scope": "openid",
    }
    resp = requests.post(TOKEN_URL, data=data, timeout=20)
    resp.raise_for_status()
    token = resp.json()["access_token"]
    return token, decode_exp(token)


def get_token(force=False):
    TOKEN_LOCK.acquire()
    try:
        now = time.time()
        if force or not TOKEN_STATE["token"] or (TOKEN_STATE["exp"] and TOKEN_STATE["exp"] < now + 30):
            token, exp = fetch_token()
            TOKEN_STATE["token"] = token
            TOKEN_STATE["exp"] = exp
        return TOKEN_STATE["token"]
    finally:
        TOKEN_LOCK.release()


def auth_headers(extra=None):
    headers = {"Authorization": "Bearer " + get_token()}
    if extra:
        headers.update(extra)
    return headers


def turtle_bytes(size, tag):
    base = (
        b'@prefix skos: <http://www.w3.org/2004/02/skos/core#> .\n'
        b'@prefix ex: <https://example.org/load#> .\n'
        b'ex:Concept a skos:Concept ;\n'
        b'    skos:prefLabel "Load"@en .\n'
    )
    tag_line = ("# %s\n" % tag).encode("utf-8")
    if size <= len(base) + len(tag_line) + 1:
        return (tag_line + base)[:size]
    pad = size - len(base) - len(tag_line) - 1
    return tag_line + b"#" + (b"x" * pad) + b"\n" + base


def create_vocabulary_api(name, description, changelog, file_bytes):
    files = [
        ("name", (None, name)),
        ("description", (None, description)),
        ("changelog", (None, changelog)),
        ("vocabularyFile", ("vocab.ttl", file_bytes, "text/turtle")),
    ]
    return requests.post(
        API_URL + "/vocabularies", headers=auth_headers(), files=files, timeout=60
    )


def create_version_api(name, description, changelog, file_bytes):
    files = [
        ("description", (None, description)),
        ("changelog", (None, changelog)),
        ("vocabularyFile", ("vocab.ttl", file_bytes, "text/turtle")),
    ]
    return requests.post(
        API_URL + "/vocabularies/%s/versions" % name,
        headers=auth_headers(),
        files=files,
        timeout=60,
    )


def register_external_api(name, namespace, file_bytes):
    files = [
        ("name", (None, name)),
        ("namespaceUri", (None, namespace)),
        ("vocabularyFile", ("ext.ttl", file_bytes, "text/turtle")),
    ]
    return requests.post(
        API_URL + "/external-vocabularies", headers=auth_headers(), files=files, timeout=60
    )


def seed_design_load():
    vocabularies = int(os.environ.get("LOAD_SEED_VOCABULARIES", "1000"))
    versions = int(os.environ.get("LOAD_SEED_VERSIONS", "20"))
    stamp = time.strftime("%H%M%S")
    for index in range(vocabularies):
        name = "Seed%s%d" % (stamp, index)
        resp = create_vocabulary_api(
            name,
            "Design load seed vocabulary %d" % index,
            "Initial version.",
            turtle_bytes(10240, "seed-%d-1" % index),
        )
        if resp.status_code != 201:
            raise RuntimeError("Seed create failed: %s %s" % (resp.status_code, resp.text[:200]))
        for version in range(2, versions + 1):
            resp = create_version_api(
                name,
                "Design load seed vocabulary %d version %d" % (index, version),
                "Seed version %d" % version,
                turtle_bytes(10240, "seed-%d-%d" % (index, version)),
            )
            if resp.status_code != 201:
                raise RuntimeError("Seed version failed: %s %s" % (resp.status_code, resp.text[:200]))


def ensure_pool():
    global POOL_READY
    POOL_LOCK.acquire()
    try:
        if POOL_READY:
            return
        if os.environ.get("LOAD_SEED", "true").lower() == "true":
            seed_design_load()
        stamp = time.strftime("%H%M%S")
        size = POOL_FILE_BYTES
        for index in range(POOL_SIZE):
            name = "LoadPool%s%d" % (stamp, index)
            resp = create_vocabulary_api(
                name,
                "Load pool vocabulary %d" % index,
                "Initial version.",
                turtle_bytes(size, "pool-%d-1" % index),
            )
            if resp.status_code != 201:
                raise RuntimeError("Pool create failed: %s %s" % (resp.status_code, resp.text[:200]))
            resp = create_version_api(
                name,
                "Load pool vocabulary %d version 2" % index,
                "Second version.",
                turtle_bytes(size, "pool-%d-2" % index),
            )
            if resp.status_code != 201:
                raise RuntimeError("Pool version failed: %s %s" % (resp.status_code, resp.text[:200]))
            POOL.append(name)
        ext_size = int(os.environ.get("LOAD_POOL_EXTERNAL_SIZE", "20"))
        ext_tag = uuid.uuid4().hex[:8]
        for index in range(ext_size):
            ext_name = "LoadExt%s%d" % (ext_tag.upper(), index)
            ns = "https://example.org/load/%s/%d" % (ext_tag, index)
            resp = register_external_api(ext_name, ns, turtle_bytes(1024, "ext-%d" % index))
            if resp.status_code != 201:
                raise RuntimeError("External pool create failed: %s %s" % (resp.status_code, resp.text[:200]))
            EXTERNAL_POOL.append(ext_name)
            EXTERNAL_NAMESPACES.append(ns)
        POOL_READY = True
    finally:
        POOL_LOCK.release()


def pick_pool_name():
    if not POOL:
        ensure_pool()
    return random.choice(POOL)


def warmup():
    headers = auth_headers()
    calls = int(os.environ.get("LOAD_WARMUP_REQUESTS", "20"))
    for index in range(calls):
        if index % 4 == 0:
            requests.get(API_URL + "/vocabularies?page=1&pageSize=20", headers=headers, timeout=30)
        elif index % 4 == 1:
            requests.get(API_URL + "/vocabularies/" + pick_pool_name(), headers=headers, timeout=30)
        elif index % 4 == 2:
            requests.get(API_URL + "/content/" + pick_pool_name(), headers=headers, timeout=30)
        else:
            requests.get(API_URL + "/external-vocabularies?page=1&pageSize=20", headers=headers, timeout=30)


@events.test_start.add_listener
def on_test_start(environment, **kwargs):
    global STARTED_AT
    ensure_pool()
    get_token(force=True)
    warmup()
    STARTED_AT = time.time()
    READY.set()


@events.test_stop.add_listener
def on_test_stop(environment, **kwargs):
    global DURATION
    ended = time.time()
    DURATION = max(ended - STARTED_AT, 0.001)
    stats = environment.runner.stats
    operations = {}
    for entry in stats.entries.values():
        if entry.name not in OPERATIONS:
            continue
        requests_count = entry.num_requests
        failures = entry.num_failures
        operations[entry.name] = {
            "category": OPERATIONS[entry.name],
            "requests": requests_count,
            "failures": failures,
            "error_rate": round((failures / requests_count) if requests_count else 0.0, 6),
            "requests_per_second": round(requests_count / DURATION, 3),
            "p50_ms": round(entry.get_response_time_percentile(0.50) or 0.0, 3),
            "p95_ms": round(entry.get_response_time_percentile(0.95) or 0.0, 3),
            "p99_ms": round(entry.get_response_time_percentile(0.99) or 0.0, 3),
        }
    read_requests = sum(v["requests"] for v in operations.values() if v["category"] == "read")
    write_requests = sum(v["requests"] for v in operations.values() if v["category"] == "write")
    report = {
        "harness": "locust",
        "locust_version": LOCUST_VERSION,
        "duration_seconds": round(DURATION, 3),
        "offered": {
            "reads_per_second": OFFERED_READS,
            "writes_per_second": OFFERED_WRITES,
            "write_file_bytes": WRITE_FILE_BYTES,
        },
        "achieved": {
            "reads_per_second": round(read_requests / DURATION, 3),
            "writes_per_second": round(write_requests / DURATION, 3),
            "read_requests": read_requests,
            "write_requests": write_requests,
            "read_target_ratio": round(
                (read_requests / DURATION) / OFFERED_READS if OFFERED_READS else 0.0, 4
            ),
            "write_target_ratio": round(
                (write_requests / DURATION) / OFFERED_WRITES if OFFERED_WRITES else 0.0, 4
            ),
        },
        "operations": operations,
    }
    path = os.path.abspath(REPORT_PATH)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as handle:
        json.dump(report, handle, indent=2, sort_keys=True)
        handle.write("\n")


class ReadUser(HttpUser):
    host = API_URL
    weight = 1
    fixed_count = 20
    wait_time = constant_pacing(1.0)

    def on_start(self):
        READY.wait()

    def _headers(self):
        return auth_headers()

    @task
    def list_vocabularies(self):
        self.client.get(
            "/vocabularies?page=1&pageSize=20&sort=name",
            headers=self._headers(),
            name="GET /vocabularies",
        )

    @task
    def vocabulary_details(self):
        name = pick_pool_name()
        self.client.get(
            "/vocabularies/%s" % name,
            headers=self._headers(),
            name="GET /vocabularies/{vocabularyName}",
        )

    @task
    def vocabulary_versions(self):
        name = pick_pool_name()
        self.client.get(
            "/vocabularies/%s/versions?page=1&pageSize=20" % name,
            headers=self._headers(),
            name="GET /vocabularies/{vocabularyName}/versions",
        )

    @task
    def version_details(self):
        name = pick_pool_name()
        self.client.get(
            "/vocabularies/%s/versions/1" % name,
            headers=self._headers(),
            name="GET /vocabularies/{vocabularyName}/versions/{version}",
        )

    @task
    def search_vocabularies(self):
        if not POOL:
            ensure_pool()
        sample = random.sample(POOL, min(10, len(POOL)))
        payload = {"items": [{"name": name} for name in sample]}
        self.client.post(
            "/vocabularies/searches",
            headers=self._headers({"Content-Type": "application/json"}),
            data=json.dumps(payload).encode("utf-8"),
            name="POST /vocabularies/searches",
        )

    @task
    def download_content(self):
        name = pick_pool_name()
        self.client.get(
            "/content/%s/versions/1" % name,
            headers=self._headers(),
            name="GET /content/{vocabularyName}/versions/{version}",
        )

    @task
    def download_latest_content(self):
        name = pick_pool_name()
        self.client.get(
            "/content/%s" % name,
            headers=self._headers(),
            name="GET /content/{vocabularyName}",
        )

    @task
    def external_list(self):
        self.client.get(
            "/external-vocabularies?page=1&pageSize=20",
            headers=self._headers(),
            name="GET /external-vocabularies",
        )

    @task
    def external_details(self):
        name = random.choice(EXTERNAL_POOL)
        self.client.get(
            "/external-vocabularies/%s" % name,
            headers=self._headers(),
            name="GET /external-vocabularies/{name}",
        )

    @task
    def external_content(self):
        name = random.choice(EXTERNAL_POOL)
        self.client.get(
            "/external-vocabularies/%s/content" % name,
            headers=self._headers(),
            name="GET /external-vocabularies/{name}/content",
        )

    @task
    def external_search(self):
        namespace = random.choice(EXTERNAL_NAMESPACES)
        self.client.post(
            "/external-vocabulary/searches",
            headers=self._headers({"Content-Type": "application/json"}),
            data=json.dumps({"namespaceUri": namespace}).encode("utf-8"),
            name="POST /external-vocabulary/searches",
        )

    @task
    def external_content_by_uri(self):
        namespace = random.choice(EXTERNAL_NAMESPACES)
        self.client.post(
            "/external-vocabularies/content",
            headers=self._headers({"Content-Type": "application/json"}),
            data=json.dumps({"namespaceUri": namespace}).encode("utf-8"),
            name="POST /external-vocabularies/content",
        )


class WriteUser(HttpUser):
    host = API_URL
    weight = 1
    fixed_count = 1
    wait_time = constant_pacing(1.0)

    def on_start(self):
        READY.wait()

    @task
    def create_vocabulary(self):
        index = next(COUNTER)
        name = "Load%s%d" % (uuid.uuid4().hex[:12].upper(), index)
        file_bytes = turtle_bytes(WRITE_FILE_BYTES, "write-create-%d" % index)
        files = [
            ("name", (None, name)),
            ("description", (None, "Load created vocabulary %d" % index)),
            ("changelog", (None, "Initial version.")),
            ("vocabularyFile", ("vocab.ttl", file_bytes, "text/turtle")),
        ]
        self.client.post(
            "/vocabularies",
            headers=auth_headers(),
            files=files,
            name="POST /vocabularies",
        )

    @task
    def create_version(self):
        name = pick_pool_name()
        index = next(COUNTER)
        file_bytes = turtle_bytes(WRITE_FILE_BYTES, "write-version-%d-%s" % (index, uuid.uuid4().hex[:8]))
        files = [
            ("description", (None, "Load version %d" % index)),
            ("changelog", (None, "Load change %d" % index)),
            ("vocabularyFile", ("vocab.ttl", file_bytes, "text/turtle")),
        ]
        self.client.post(
            "/vocabularies/%s/versions" % name,
            headers=auth_headers(),
            files=files,
            name="POST /vocabularies/{vocabularyName}/versions",
        )
