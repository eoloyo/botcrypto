import json
import os
from pathlib import Path
import subprocess
import time
from urllib.parse import urlencode

ROOT = Path(__file__).resolve().parents[1]
PROJECT = "vm-factory-run14-ocmi1"
COMPOSE = ["docker", "compose", "-p", PROJECT, "-f", str(ROOT / "compose.yaml")]


def run(args, **kwargs):
    return subprocess.run(args, text=True, capture_output=True, **kwargs)


def compose(*args, check=True):
    result = run([*COMPOSE, *args])
    if check and result.returncode:
        raise RuntimeError(result.stderr.strip() or result.stdout.strip())
    return result


def secrets():
    values = {}
    for line in (ROOT / ".env").read_text(encoding="utf-8").splitlines():
        if line and not line.startswith("#") and "=" in line:
            key, value = line.split("=", 1)
            values[key] = value
    os.environ.update(values)


def store_container():
    result = compose("ps", "-q", "store")
    container = result.stdout.strip()
    if not container:
        raise RuntimeError("The Fuseki store is not running")
    return container


def store_image(container=None):
    result = run(["docker", "inspect", "-f", "{{.Config.Image}}", container or store_container()])
    if result.returncode:
        raise RuntimeError(result.stderr.strip())
    return result.stdout.strip()


def admin(*args, timeout=300):
    secrets()
    command = [
        "docker",
        "exec",
        "-e",
        "STORE_ADMIN_PASSWORD",
        store_container(),
        "sh",
        "-c",
        'auth=$(printf "admin:%s" "$STORE_ADMIN_PASSWORD" | base64 -w0); wget -qO- --header="Authorization: Basic $auth" "$@"',
        "sh",
        *args,
    ]
    result = run(command, timeout=timeout)
    if result.returncode:
        raise RuntimeError(result.stderr.strip() or result.stdout.strip())
    return result.stdout


def url(path):
    return "http://127.0.0.1:3030" + path


def get(path):
    return admin(url(path))


def post(path, data="", content_type=None):
    args = []
    if content_type:
        args.append(f"--header=Content-Type: {content_type}")
    args.extend([f"--post-data={data}", url(path)])
    return admin(*args)


def post_file(path, file_name, content_type):
    return admin(
        f"--header=Content-Type: {content_type}",
        f"--post-file={file_name}",
        url(path),
        timeout=600,
    )


def delete(path):
    return admin("--method=DELETE", url(path))


def wait_task(response, timeout=600):
    task_id = json.loads(response)["taskId"]
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        task = json.loads(get(f"/$/tasks/{task_id}"))
        if task.get("finished"):
            if task.get("success") is True:
                return task
            raise RuntimeError(f"Fuseki task {task_id} failed")
        time.sleep(0.2)
    raise TimeoutError(f"Fuseki task {task_id} did not finish")


def dataset_count(dataset):
    query = "SELECT (COUNT(*) AS ?count) WHERE { { ?s ?p ?o } UNION { GRAPH ?g { ?s ?p ?o } } }"
    response = json.loads(get(f"/{dataset}/query?" + urlencode({"query": query})))
    return int(response["results"]["bindings"][0]["count"]["value"])


def create_dataset(dataset):
    data = urlencode({"dbName": dataset, "dbType": "tdb2"})
    return post(
        "/$/datasets",
        data,
        "application/x-www-form-urlencoded",
    )


def exec_store(*args, check=True):
    result = run(["docker", "exec", store_container(), *args])
    if check and result.returncode:
        raise RuntimeError(result.stderr.strip() or result.stdout.strip())
    return result


def wait_store(timeout=90):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        try:
            get("/$/ping")
            return
        except RuntimeError:
            time.sleep(1)
    raise TimeoutError("Fuseki did not become ready")
