import json
import os
import random
import time
import uuid

from gevent import sleep, spawn
from locust import HttpUser, constant, constant_throughput, events, task

from common import API_URL, REPORTS, TokenProvider, api_url, env_int, load_metadata, turtle_bytes


MODE = os.getenv("LOAD_MODE", "throughput")
METADATA = load_metadata()
TOKENS = TokenProvider()
WARMUP = env_int("LOAD_WARMUP", 10)
WRITE_BYTES = env_int("LOAD_WRITE_BYTES", 1048576)
MEASUREMENT_STARTED = None

READ_OPERATIONS = [
    "GET /vocabularies",
    "GET /vocabularies/{vocabularyName}",
    "GET /vocabularies/{vocabularyName}/versions",
    "GET /vocabularies/{vocabularyName}/versions/{version}",
    "POST /vocabularies/searches",
    "GET /content/{vocabularyName}",
    "GET /content/{vocabularyName}/versions/{version}",
    "GET /external-vocabularies",
    "GET /external-vocabularies/{name}",
    "POST /external-vocabulary/searches",
    "POST /external-vocabularies/content",
    "GET /external-vocabularies/{name}/content",
]
WRITE_OPERATIONS = [
    "POST /vocabularies",
    "POST /vocabularies/{vocabularyName}/versions",
]
FIVE_OPERATIONS = [
    "POST /vocabularies (5 MB)",
    "POST /vocabularies/{vocabularyName}/versions (5 MB)",
]


class LoadUser(HttpUser):
    abstract = True

    def api(self, method, path, operation, user="ga-admin", **kwargs):
        headers = TOKENS.headers(user)
        headers.update(kwargs.pop("headers", {}) or {})
        kwargs.setdefault("timeout", float(os.getenv("API_TIMEOUT", "90")))
        return self.client.request(method.upper(), api_url(path), name=operation, headers=headers, **kwargs)

    def vocabulary(self):
        return random.choice(METADATA["vocabularies"])

    def version(self):
        return random.randint(1, METADATA["versions"])

    def internal_search(self):
        items = [{"name": self.vocabulary()} for _ in range(10)]
        self.api("POST", "/vocabularies/searches", "POST /vocabularies/searches", "ga-viewer", json={"items": items})

    def external_search(self):
        external = METADATA["external"]
        values = [external["namespace"], external["alias"]]
        values.extend("https://example.com/" + METADATA["run_id"] + "/missing/" + str(index) for index in range(8))
        self.api("POST", "/external-vocabulary/searches", "POST /external-vocabulary/searches", "ga-viewer", json={"namespaceUris": values})

    def create_write(self, size, operation):
        marker = uuid.uuid4().hex
        vocabulary_name = ("Load" + METADATA["run_id"] + "W" + marker)[:64]
        namespace = "https://example.com/" + METADATA["run_id"] + "/write/" + marker + "#"
        content = turtle_bytes(namespace, size, marker)
        self.api(
            "POST",
            "/vocabularies",
            operation,
            data={"name": vocabulary_name, "description": "Load write " + marker, "changelog": "Load change."},
            files={"vocabularyFile": ("vocabulary.ttl", content, "text/turtle")},
        )

    def version_write(self, size, operation):
        marker = uuid.uuid4().hex
        vocabulary_name = METADATA["write_name"]
        content = turtle_bytes(METADATA["write_namespace"], size, marker)
        self.api(
            "POST",
            "/vocabularies/" + vocabulary_name + "/versions",
            operation,
            data={"description": "Load write " + marker, "changelog": "Load change " + marker},
            files={"vocabularyFile": ("vocabulary.ttl", content, "text/turtle")},
        )


class ReadUser(LoadUser):
    wait_time = constant_throughput(10 / 19)

    @task
    def read(self):
        random.choice((
            self.list_vocabularies,
            self.vocabulary_details,
            self.version_history,
            self.version_details,
            self.download_latest,
            self.download_version,
            self.list_external,
            self.external_details,
            self.external_content_by_namespace,
            self.external_content_by_name,
        ))()

    def list_vocabularies(self):
        self.api("GET", "/vocabularies?page=1&pageSize=20", "GET /vocabularies", "ga-viewer")

    def vocabulary_details(self):
        name = self.vocabulary()
        self.api("GET", "/vocabularies/" + name, "GET /vocabularies/{vocabularyName}", "ga-viewer")

    def version_history(self):
        name = self.vocabulary()
        self.api("GET", "/vocabularies/" + name + "/versions?page=1&pageSize=20", "GET /vocabularies/{vocabularyName}/versions", "ga-viewer")

    def version_details(self):
        name = self.vocabulary()
        self.api("GET", "/vocabularies/" + name + "/versions/" + str(self.version()), "GET /vocabularies/{vocabularyName}/versions/{version}", "ga-viewer")

    def download_latest(self):
        name = self.vocabulary()
        self.api("GET", "/content/" + name, "GET /content/{vocabularyName}", "ga-viewer")

    def download_version(self):
        name = self.vocabulary()
        self.api("GET", "/content/" + name + "/versions/" + str(self.version()), "GET /content/{vocabularyName}/versions/{version}", "ga-viewer")

    def list_external(self):
        self.api("GET", "/external-vocabularies?page=1&pageSize=20", "GET /external-vocabularies", "ga-viewer")

    def external_details(self):
        name = METADATA["external"]["name"]
        self.api("GET", "/external-vocabularies/" + name, "GET /external-vocabularies/{name}", "ga-viewer")

    def external_content_by_namespace(self):
        namespace = METADATA["external"]["alias"]
        self.api("POST", "/external-vocabularies/content", "POST /external-vocabularies/content", "ga-viewer", json={"namespaceUri": namespace})

    def external_content_by_name(self):
        name = METADATA["external"]["name"]
        self.api("GET", "/external-vocabularies/" + name + "/content", "GET /external-vocabularies/{name}/content", "ga-viewer")


class SearchUser(LoadUser):
    wait_time = constant_throughput(1)

    @task
    def search(self):
        random.choice((self.search_internal, self.search_external))()

    def search_internal(self):
        self.internal_search()

    def search_external(self):
        self.external_search()


class WriteUser(LoadUser):
    wait_time = constant_throughput(1)

    @task
    def write(self):
        random.choice((self.create_vocabulary, self.create_version))()

    def create_vocabulary(self):
        self.create_write(WRITE_BYTES, "POST /vocabularies")

    def create_version(self):
        self.version_write(WRITE_BYTES, "POST /vocabularies/{vocabularyName}/versions")


class CreateFiveMbUser(LoadUser):
    wait_time = constant(3600)

    @task
    def create_five_mb(self):
        self.create_write(5 * 1024 * 1024, "POST /vocabularies (5 MB)")


class VersionFiveMbUser(LoadUser):
    wait_time = constant(3600)

    @task
    def version_five_mb(self):
        self.version_write(5 * 1024 * 1024, "POST /vocabularies/{vocabularyName}/versions (5 MB)")


ReadUser.fixed_count = 19 if MODE == "throughput" else 0
SearchUser.fixed_count = 10 if MODE == "throughput" else 0
WriteUser.fixed_count = 1 if MODE == "throughput" else 0
CreateFiveMbUser.fixed_count = 2 if MODE == "five-mb" else 0
VersionFiveMbUser.fixed_count = 2 if MODE == "five-mb" else 0


@events.test_start.add_listener
def start_measurement(environment, **kwargs):
    global MEASUREMENT_STARTED
    if MODE == "five-mb":
        MEASUREMENT_STARTED = time.time()

        def stop_after_four():
            while sum(entry.num_requests for entry in environment.stats.entries.values()) < 4:
                sleep(0.1)
            environment.runner.quit()

        spawn(stop_after_four)
    else:
        MEASUREMENT_STARTED = None

        def reset_after_warmup():
            global MEASUREMENT_STARTED
            sleep(WARMUP)
            environment.stats.reset_all()
            MEASUREMENT_STARTED = time.time()

        spawn(reset_after_warmup)


@events.test_stop.add_listener
def write_report(environment, **kwargs):
    global MEASUREMENT_STARTED
    if MEASUREMENT_STARTED is None:
        MEASUREMENT_STARTED = time.time()
    duration = max(0.001, time.time() - MEASUREMENT_STARTED)
    if MODE == "throughput":
        duration = min(duration, float(env_int("LOAD_DURATION", 300)))
    expected = FIVE_OPERATIONS if MODE == "five-mb" else READ_OPERATIONS + WRITE_OPERATIONS
    entries = {entry.name: entry for entry in environment.stats.entries.values()}
    operations = {}
    for operation in expected:
        entry = entries.get(operation)
        requests = entry.num_requests if entry else 0
        failures = entry.num_failures if entry else 0
        target = 30000 if MODE == "five-mb" else (3000 if operation in WRITE_OPERATIONS else 300)
        p95 = entry.get_response_time_percentile(0.95) if requests else None
        error_rate = failures / requests if requests else None
        operations[operation] = {
            "requests": requests,
            "failures": failures,
            "p50_ms": entry.get_response_time_percentile(0.5) if requests else None,
            "p95_ms": p95,
            "p99_ms": entry.get_response_time_percentile(0.99) if requests else None,
            "error_rate": error_rate,
            "achieved_rps": requests / duration,
            "target_p95_ms": target,
            "verdict": "met" if requests and not failures and p95 <= target else "not_met",
        }
    report = {
        "mode": MODE,
        "api_url": API_URL,
        "duration_seconds": duration,
        "operations": operations,
    }
    if MODE == "throughput":
        read_requests = sum(operations[operation]["requests"] for operation in READ_OPERATIONS)
        read_failures = sum(operations[operation]["failures"] for operation in READ_OPERATIONS)
        write_requests = sum(operations[operation]["requests"] for operation in WRITE_OPERATIONS)
        write_failures = sum(operations[operation]["failures"] for operation in WRITE_OPERATIONS)
        read_rps = read_requests / duration
        write_rps = write_requests / duration
        throughput = {
            "governance_authority_users": 20,
            "consuming_services": 10,
            "reads": {
                "offered_rps": 20,
                "achieved_rps": read_rps,
                "error_rate": read_failures / read_requests if read_requests else None,
                "minimum_rps": 19,
            },
            "writes": {
                "offered_rps": 1,
                "achieved_rps": write_rps,
                "error_rate": write_failures / write_requests if write_requests else None,
                "minimum_rps": 0.95,
            },
        }
        throughput_met = (
            read_rps >= 19
            and write_rps >= 0.95
            and not read_failures
            and not write_failures
            and all(item["verdict"] == "met" for item in operations.values())
        )
        report["throughput"] = throughput
        report["verdict"] = "met" if throughput_met else "not_met"
    else:
        report["verdict"] = "met" if all(item["verdict"] == "met" for item in operations.values()) else "not_met"
    REPORTS.mkdir(parents=True, exist_ok=True)
    (REPORTS / ("load-" + MODE + ".json")).write_text(json.dumps(report, indent=2) + "\n")
