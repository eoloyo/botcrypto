import concurrent.futures
import json
import math
import os
import re
import threading
import time
import uuid
from datetime import datetime, timedelta
from urllib.parse import parse_qsl, urlencode, urlsplit

from behave import step

from support.api_client import field, jwt_claims, padded_turtle, response_json, valid_turtle, work_path

def sub(context, value):
    result = str(value).replace('\\"', '"').replace("{run}", context.run_id).replace("{contentBase}", context.client.content_base)
    replacements = {
        "{name64}": ("N" + context.run_id).ljust(64, "A"),
        "{name65}": ("N" + context.run_id).ljust(65, "A"),
        "{text1000}": ("Description " + context.run_id).ljust(1000, "x"),
        "{text1001}": ("Description " + context.run_id).ljust(1001, "x"),
    }
    for key, replacement in replacements.items():
        if key in result:
            result = result.replace(key, replacement)
    if "{aliases20}" in result:
        aliases = [f"https://example.org/{context.run_id}/alias/{index}" for index in range(20)]
        result = result.replace("{aliases20}", json.dumps(aliases, separators=(",", ":")))
    if "{longUrl}" in result:
        result = result.replace("{longUrl}", "A" * int(os.environ.get("LONG_URL_SIZE", "1000000")))
    if "{longHeader}" in result:
        result = result.replace("{longHeader}", "x" * int(os.environ.get("LONG_HEADER_SIZE", "100000")))
    for count in (100, 101):
        key = "{items" + str(count) + "}"
        if key in result:
            payload = json.dumps({"items": [{"name": "Vocab" + context.run_id} for _ in range(count)]}, separators=(",", ":"))
            result = result.replace(key, payload)
        key = "{external" + str(count) + "}"
        if key in result:
            uris = [f"https://example.org/{context.run_id}/namespace/{index}" for index in range(count)]
            result = result.replace(key, json.dumps({"namespaceUris": uris}, separators=(",", ":")))
    for count, namespace_count in ((100, 50), (101, 51)):
        key = "{externalBoth" + str(count) + "}"
        if key in result:
            payload = {
                "namespaceUris": [f"https://example.org/{context.run_id}/n/{i}" for i in range(namespace_count)],
                "aliasUris": [f"https://example.org/{context.run_id}/a/{i}" for i in range(50)],
            }
            result = result.replace(key, json.dumps(payload, separators=(",", ":")))
    for count in (1000, 1001):
        key = "{semantic" + str(count) + "}"
        if key in result:
            lines = [
                f"@prefix ex: <http://example.org/{context.run_id}/{count}/> .",
                "@prefix skos: <http://www.w3.org/2004/02/skos/core#> .",
            ]
            lines.extend(f"ex:s{index} skos:prefLabel \"first\"@en, \"second\"@en ." for index in range(count))
            result = result.replace(key, "\n".join(lines) + "\n")
    for key, replacement in context.variables.items():
        result = result.replace("{" + key + "}", str(replacement))
    return result


def name(context, value):
    return sub(context, value)


def save_response(context, response):
    context.response = response
    context.elapsed = response.elapsed_seconds
    return response


def send(context, method, path, **kwargs):
    return save_response(context, context.client.request(
        method,
        sub(context, path),
        user=context.user,
        token=context.token_override,
        headers=context.headers,
        **kwargs,
    ))


def create_vocabulary(context, vocabulary_name, content=None, description=None, changelog="Initial version.", user="ga-admin"):
    vocabulary_name = name(context, vocabulary_name)
    content = content if content is not None else valid_turtle(context.run_id + vocabulary_name)
    description = description if description is not None else f"Description of {vocabulary_name}"
    response = context.client.request(
        "POST",
        "/vocabularies",
        user=user,
        data=[("name", vocabulary_name), ("description", description), ("changelog", changelog)],
        files=[("vocabularyFile", ("vocabulary.ttl", content, "text/turtle"))],
    )
    assert response.status_code == 201, f"Setup create failed for {vocabulary_name}: {response.status_code} {response.text[:1000]}"
    context.variables["lastCreated"] = vocabulary_name
    return response


def create_version(context, vocabulary_name, content=None, description=None, changelog=None, user="ga-admin"):
    vocabulary_name = name(context, vocabulary_name)
    content = content if content is not None else valid_turtle(context.run_id + vocabulary_name + str(time.time_ns()))
    description = description if description is not None else f"Description {time.time_ns()}"
    changelog = changelog if changelog is not None else f"Change {time.time_ns()}"
    response = context.client.request(
        "POST",
        f"/vocabularies/{vocabulary_name}/versions",
        user=user,
        data=[("description", description), ("changelog", changelog)],
        files=[("vocabularyFile", ("vocabulary.ttl", content, "text/turtle"))],
    )
    assert response.status_code == 201, f"Setup version failed for {vocabulary_name}: {response.status_code} {response.text[:1000]}"
    return response


def register_external(context, external_name, namespace, aliases=None, content=None, description="External description"):
    external_name = name(context, external_name)
    namespace = name(context, namespace)
    content = content if content is not None else valid_turtle(context.run_id + external_name)
    data = [("name", external_name), ("namespaceUri", namespace)]
    for alias in aliases or []:
        data.append(("aliasUris", name(context, alias)))
    if description is not None:
        data.append(("description", description))
    data.append(("sourceUri", f"https://example.org/source/{context.run_id}/{external_name}"))
    response = context.client.request(
        "POST",
        "/external-vocabularies",
        user="ga-admin",
        data=data,
        files=[("vocabularyFile", ("external.ttl", content, "text/turtle"))],
    )
    assert response.status_code == 201, f"Setup external registration failed: {response.status_code} {response.text[:1000]}"
    return response


def set_vocabulary_status(context, vocabulary_name, status):
    response = context.client.request(
        "PATCH", f"/vocabularies/{name(context, vocabulary_name)}", user="ga-admin", json_body={"status": status}
    )
    assert response.status_code == 200, f"Setup status failed: {response.status_code} {response.text[:1000]}"
    return response


def body(context):
    return response_json(context.response)


def issues(context):
    return body(context).get("issues", [])


def find_issue(context, issue_name, location=None):
    issue_name = sub(context, issue_name)
    matches = [issue for issue in issues(context) if issue.get("name") == issue_name and (location is None or issue.get("in") == location)]
    assert matches, f"No issue named {issue_name!r} in {location or 'any location'}: {issues(context)!r}"
    return matches[0]


@step('I am authenticated as "{user}"')
def authenticated(context, user):
    context.user = sub(context, user)
    context.token_override = None
    context.client.get_token(context.user)


@step("I am not authenticated")
def not_authenticated(context):
    context.user = None
    context.token_override = None


@step('I use a token from client "{client}"')
def token_from_client(context, client):
    context.user = None
    context.token_override = context.client.get_token("ga-admin", sub(context, client))


@step("I use a token from the other issuer")
def token_from_other_issuer(context):
    context.user = None
    context.token_override = context.client.get_token("ga-admin", "default", other_issuer=True)


@step('I use an invalid token')
def invalid_token(context):
    context.user = None
    context.token_override = "not-a-valid-jwt"


@step("the request file content is")
def request_file_content(context):
    context.request_file = sub(context, context.text).encode()
    context.raw_body = None


@step('the request file is "{path}"')
def request_file(context, path):
    context.request_file = (work_path(sub(context, path))).read_bytes()
    context.raw_body = None


@step("a Turtle file of {size:d} bytes")
def turtle_file_size(context, size):
    context.request_file = padded_turtle(valid_turtle(context.run_id), size)
    assert len(context.request_file) == size
    context.raw_body = None


@step('a vocabulary "{vocabulary_name}" exists')
def vocabulary_exists(context, vocabulary_name):
    create_vocabulary(context, vocabulary_name)


@step('a vocabulary "{vocabulary_name}" exists with description "{description}"')
def vocabulary_with_description(context, vocabulary_name, description):
    create_vocabulary(context, vocabulary_name, description=sub(context, description))


@step('a vocabulary "{vocabulary_name}" exists from the request file with description "{description}"')
def vocabulary_from_request_file(context, vocabulary_name, description):
    create_vocabulary(context, vocabulary_name, content=context.request_file, description=sub(context, description))


@step('a vocabulary "{vocabulary_name}" has {count:d} versions')
def vocabulary_with_versions(context, vocabulary_name, count):
    create_vocabulary(context, vocabulary_name)
    for _ in range(1, count):
        create_version(context, vocabulary_name)


@step('a deprecated vocabulary "{vocabulary_name}" exists')
def deprecated_vocabulary(context, vocabulary_name):
    create_vocabulary(context, vocabulary_name)
    set_vocabulary_status(context, vocabulary_name, "DEPRECATED")


@step('vocabulary "{vocabulary_name}" is changed to vocabulary status "{status}"')
def change_setup_status(context, vocabulary_name, status):
    set_vocabulary_status(context, vocabulary_name, status)


@step('version {version:d} of vocabulary "{vocabulary_name}" has version status "{status}"')
def change_setup_version_status(context, version, vocabulary_name, status):
    response = context.client.request(
        "PATCH",
        f"/vocabularies/{name(context, vocabulary_name)}/versions/{version}",
        user="ga-admin",
        json_body={"status": status},
    )
    assert response.status_code == 200, f"Setup version status failed: {response.status_code} {response.text[:1000]}"


@step('an external vocabulary "{external_name}" exists with namespace "{namespace}"')
def external_exists(context, external_name, namespace):
    register_external(context, external_name, namespace)


@step('an external vocabulary "{external_name}" has namespace "{namespace}" and aliases "{aliases}"')
def external_with_aliases(context, external_name, namespace, aliases):
    register_external(context, external_name, namespace, [item.strip() for item in aliases.split(",")])


@step('vocabularies "{names}" exist')
def vocabularies_exist(context, names):
    for vocabulary_name in names.split(","):
        create_vocabulary(context, vocabulary_name.strip())


@step('the current history of "{vocabulary_name}" is recorded')
def record_history(context, vocabulary_name):
    response = context.client.request(
        "GET", f"/vocabularies/{name(context, vocabulary_name)}/versions?pageSize=100", user="ga-admin"
    )
    assert response.status_code == 200
    context.recorded_history = response.json()["items"]


@step('the current vocabulary detail of "{vocabulary_name}" is recorded')
def record_vocabulary(context, vocabulary_name):
    response = context.client.request("GET", f"/vocabularies/{name(context, vocabulary_name)}", user="ga-admin")
    assert response.status_code == 200
    context.recorded_vocabulary = response.json()


@step("I wait {seconds:f} seconds")
def wait_seconds(context, seconds):
    time.sleep(seconds)


@step('a JSON status body of {size:d} bytes for status "{status}"')
def json_body_size(context, size, status):
    raw = json.dumps({"status": status}, separators=(",", ":")).encode()
    assert len(raw) <= size
    context.raw_body = raw + b" " * (size - len(raw))
    context.raw_content_type = "application/json"


@step('header "{header}" is "{value}"')
def request_header(context, header, value):
    context.headers[header] = sub(context, value)


@step('header "{header}" is absent')
def request_header_absent(context, header):
    context.headers[header] = None


@step("I create a vocabulary with a unique three-character name")
def create_unique_short_name(context):
    alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
    for _ in range(100):
        random_value = uuid.uuid4().int
        candidate = "A" + alphabet[random_value % len(alphabet)] + alphabet[(random_value // len(alphabet)) % len(alphabet)]
        response = context.client.request(
            "POST",
            "/vocabularies",
            user=context.user,
            token=context.token_override,
            data=[("name", candidate), ("description", "Three characters " + context.run_id), ("changelog", "Initial version.")],
            files=[("vocabularyFile", ("vocabulary.ttl", valid_turtle(context.run_id + candidate), "text/turtle"))],
        )
        if response.status_code == 409:
            continue
        context.variables["shortName"] = candidate
        save_response(context, response)
        return
    raise AssertionError("Could not allocate a unique three-character vocabulary name")


@step('I send a multipart create of {size:d} bytes for "{vocabulary_name}" with {count:d} additional empty-name parts')
def send_sized_multipart(context, size, vocabulary_name, count):
    boundary = "----VocabularyTest" + context.run_id

    def part(field_name, content, filename=None):
        disposition = f'Content-Disposition: form-data; name="{field_name}"'
        if filename:
            disposition += f'; filename="{filename}"'
        headers = disposition + "\r\n"
        if filename:
            headers += "Content-Type: text/turtle\r\n"
        return b"--" + boundary.encode() + b"\r\n" + headers.encode() + b"\r\n" + content + b"\r\n"

    vocabulary_name = name(context, vocabulary_name)
    regular = [
        part("name", vocabulary_name.encode()),
        part("description", b"Sized multipart"),
        part("changelog", b"Initial version."),
        part("vocabularyFile", valid_turtle(context.run_id + vocabulary_name), "vocabulary.ttl"),
    ]
    regular.extend(part("", b"ignored") for _ in range(count))
    closing = b"--" + boundary.encode() + b"--\r\n"
    base = b"".join(regular) + part("", b"") + closing
    remaining = size - len(base)
    assert remaining >= 0, f"Multipart prefix is already {len(base)} bytes"
    raw = b"".join(regular) + part("", b"x" * remaining) + closing
    assert len(raw) == size
    send(context, "POST", "/vocabularies", raw=raw, content_type=f"multipart/form-data; boundary={boundary}", timeout=120)


@step('I send create with field "{field_name}" containing {size:d} bytes')
def send_large_text_field(context, field_name, size):
    value = ("x" * size).encode()
    save_response(context, context.client.request(
        "POST",
        "/vocabularies",
        user=context.user,
        token=context.token_override,
        headers=context.headers,
        data=[(key, item) for key, item in [("name", "Vocab" + context.run_id), ("description", "Description"), ("changelog", "Initial version.")] if key != field_name] + [(field_name, value)],
        files=[("vocabularyFile", ("vocabulary.ttl", valid_turtle(context.run_id), "text/turtle"))],
        timeout=120,
    ))


@step('I send "{method}" to "{path}"')
def send_simple(context, method, path):
    send(context, sub(context, method), path)


@step('I send "{method}" to "{path}" with JSON')
def send_json(context, method, path):
    payload = sub(context, context.text).encode()
    send(context, sub(context, method), path, raw=payload, content_type="application/json")


@step('I send "{method}" to "{path}" with raw body "{raw}" and content type {content_type}')
def send_raw(context, method, path, raw, content_type):
    send(context, sub(context, method), path, raw=sub(context, raw).encode(), content_type=sub(context, content_type))


@step('I send "{method}" to "{path}" with the prepared raw body')
def send_prepared_raw(context, method, path):
    send(context, sub(context, method), path, raw=context.raw_body, content_type=context.raw_content_type)


@step('I send "{method}" to "{path}" with form fields')
def send_form(context, method, path):
    data = [(row["field"], sub(context, row["value"])) for row in context.table]
    files = []
    if context.request_file is not None:
        files.append(("vocabularyFile", ("vocabulary.ttl", context.request_file, "text/turtle")))
    send(context, sub(context, method), path, data=data, files=files)


@step('I send "{method}" to "{path}" with form fields and {count:d} additional empty-name parts')
def send_form_empty_parts(context, method, path, count):
    data = [(row["field"], sub(context, row["value"])) for row in context.table]
    data.extend([("", "ignored")] * count)
    files = []
    if context.request_file is not None:
        files.append(("vocabularyFile", ("vocabulary.ttl", context.request_file, "text/turtle")))
    send(context, sub(context, method), path, data=data, files=files)


@step('I read vocabulary "{vocabulary_name}"')
def read_vocabulary(context, vocabulary_name):
    send(context, "GET", f"/vocabularies/{name(context, vocabulary_name)}")


@step('I read version {version:d} of "{vocabulary_name}"')
def read_version(context, version, vocabulary_name):
    send(context, "GET", f"/vocabularies/{name(context, vocabulary_name)}/versions/{version}")


@step('I read the history of "{vocabulary_name}"')
def read_history(context, vocabulary_name):
    send(context, "GET", f"/vocabularies/{name(context, vocabulary_name)}/versions?pageSize=100")


@step('I download the latest content of "{vocabulary_name}"')
def download_latest(context, vocabulary_name):
    send(context, "GET", f"/content/{name(context, vocabulary_name)}")


@step('I download version {version:d} of "{vocabulary_name}"')
def download_version(context, version, vocabulary_name):
    send(context, "GET", f"/content/{name(context, vocabulary_name)}/versions/{version}")


@step('I filter vocabularies by creation date of "{vocabulary_name}"')
def filter_creation_date(context, vocabulary_name):
    vocabulary_name = name(context, vocabulary_name)
    detail = context.client.request("GET", f"/vocabularies/{vocabulary_name}", user="ga-admin").json()
    query = urlencode({"name": vocabulary_name, "creationDate": detail["creationDate"][:10]})
    send(context, "GET", f"/vocabularies?{query}")


@step('I filter vocabularies by exact creation time of "{vocabulary_name}"')
def filter_creation_time(context, vocabulary_name):
    vocabulary_name = name(context, vocabulary_name)
    detail = context.client.request("GET", f"/vocabularies/{vocabulary_name}", user="ga-admin").json()
    query = urlencode({"name": vocabulary_name, "creationDate": detail["creationDate"]})
    send(context, "GET", f"/vocabularies?{query}")


@step('I filter vocabularies by exact creation time without offset of "{vocabulary_name}"')
def filter_creation_time_without_offset(context, vocabulary_name):
    vocabulary_name = name(context, vocabulary_name)
    detail = context.client.request("GET", f"/vocabularies/{vocabulary_name}", user="ga-admin").json()
    created = detail["creationDate"]
    assert created.endswith("Z"), created
    query = urlencode({"name": vocabulary_name, "creationDate": created[:-1]})
    send(context, "GET", f"/vocabularies?{query}")


@step('I filter vocabularies by creation time with a raw plus offset of "{vocabulary_name}"')
def filter_creation_plus_offset(context, vocabulary_name):
    vocabulary_name = name(context, vocabulary_name)
    detail = context.client.request("GET", f"/vocabularies/{vocabulary_name}", user="ga-admin").json()
    created = datetime.strptime(detail["creationDate"], "%Y-%m-%dT%H:%M:%SZ")
    local = created + timedelta(hours=1)
    value = local.strftime("%Y-%m-%dT%H:%M:%S") + "+01:00"
    send(context, "GET", f"/vocabularies?name={vocabulary_name}&creationDate={value}")


@step('I filter vocabularies by last update date of "{vocabulary_name}"')
def filter_update_date(context, vocabulary_name):
    vocabulary_name = name(context, vocabulary_name)
    detail = context.client.request("GET", f"/vocabularies/{vocabulary_name}", user="ga-admin").json()
    query = urlencode({"name": vocabulary_name, "lastUpdated": detail["lastUpdateDate"][:10]})
    send(context, "GET", f"/vocabularies?{query}")


@step("I send 10 list reads to prime the store breaker")
def prime_store_breaker(context):
    context.parallel_responses = [
        context.client.request("GET", "/vocabularies", user=context.user, token=context.token_override) for _ in range(10)
    ]
    assert all(response.status_code == 503 for response in context.parallel_responses)


@step("I send 12 requests with an invalid token to \"/vocabularies\"")
def repeated_invalid_tokens(context):
    context.parallel_responses = [
        context.client.request("GET", "/vocabularies", token="not-a-valid-jwt") for _ in range(12)
    ]


@step('I wait for the short token to expire')
def wait_for_token_expiry(context):
    expiry = float(jwt_claims(context.token_override)["exp"])
    time.sleep(max(0, expiry - time.time()) + 1.5)


@step('I register "{external_name}" with namespace "{namespace}" and {count:d} aliases')
def register_with_aliases(context, external_name, namespace, count):
    external_name = name(context, external_name)
    namespace = name(context, namespace)
    data = [("name", external_name), ("namespaceUri", namespace), ("description", "Alias limit")]
    data.extend(("aliasUris", f"https://example.org/{context.run_id}/alias/{index}") for index in range(count))
    save_response(context, context.client.request(
        "POST",
        "/external-vocabularies",
        user=context.user,
        token=context.token_override,
        headers=context.headers,
        data=data,
        files=[("vocabularyFile", ("external.ttl", valid_turtle(context.run_id + external_name), "text/turtle"))],
    ))


@step('I send {count:d} parallel new versions to "{vocabulary_name}"')
def parallel_versions(context, count, vocabulary_name):
    vocabulary_name = name(context, vocabulary_name)
    token = context.client.get_token("ga-admin")
    barrier = threading.Barrier(count)

    def invoke(index):
        content = valid_turtle(context.run_id + vocabulary_name + str(index))
        barrier.wait()
        return context.client.request(
            "POST",
            f"/vocabularies/{vocabulary_name}/versions",
            token=token,
            data=[("description", f"Parallel {index}"), ("changelog", f"Parallel change {index}")],
            files=[("vocabularyFile", (f"v{index}.ttl", content, "text/turtle"))],
            timeout=90,
        )

    with concurrent.futures.ThreadPoolExecutor(max_workers=count) as executor:
        context.parallel_responses = list(executor.map(invoke, range(count)))


@step('I send 2 parallel status PATCH requests to "{vocabulary_name}" with status "{status}"')
def parallel_status_patches(context, vocabulary_name, status):
    vocabulary_name = name(context, vocabulary_name)
    token = context.client.get_token("ga-admin")
    barrier = threading.Barrier(2)

    def invoke(_):
        barrier.wait()
        return context.client.request(
            "PATCH",
            f"/vocabularies/{vocabulary_name}",
            token=token,
            json_body={"status": status},
            timeout=90,
        )

    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as executor:
        context.parallel_responses = list(executor.map(invoke, range(2)))


@step('I send {count:d} parallel create requests for "{vocabulary_name}"')
def parallel_creates(context, count, vocabulary_name):
    vocabulary_name = name(context, vocabulary_name)
    token = context.client.get_token("ga-admin")
    barrier = threading.Barrier(count)

    def invoke(_):
        barrier.wait()
        return context.client.request(
            "POST",
            "/vocabularies",
            token=token,
            data=[("name", vocabulary_name), ("description", "Same request"), ("changelog", "Initial version.")],
            files=[("vocabularyFile", ("vocabulary.ttl", valid_turtle(context.run_id + vocabulary_name), "text/turtle"))],
            timeout=90,
        )

    with concurrent.futures.ThreadPoolExecutor(max_workers=count) as executor:
        context.parallel_responses = list(executor.map(invoke, range(count)))


@step("I send {count:d} parallel large create requests")
def parallel_large_creates(context, count):
    token = context.client.get_token("ga-admin")
    barrier = threading.Barrier(count)

    def invoke(index):
        vocabulary_name = f"Large{context.run_id}{index}"
        content = padded_turtle(valid_turtle(context.run_id + str(index)), 5 * 1024 * 1024)
        barrier.wait()
        return context.client.request(
            "POST",
            "/vocabularies",
            token=token,
            data=[("name", vocabulary_name), ("description", "Large upload"), ("changelog", "Initial version.")],
            files=[("vocabularyFile", ("large.ttl", content, "text/turtle"))],
            timeout=120,
        )

    with concurrent.futures.ThreadPoolExecutor(max_workers=count) as executor:
        context.parallel_responses = list(executor.map(invoke, range(count)))


@step("the response status is {status:d}")
def response_status(context, status):
    assert context.response is not None
    assert context.response.status_code == status, f"Expected {status}, got {context.response.status_code}: {context.response.text[:1500]}"


@step('the response is a problem with type "{problem_type}"')
def problem_type(context, problem_type):
    response_status(context, context.response.status_code)
    assert context.response.status_code >= 400
    assert context.response.headers.get("Content-Type", "").split(";")[0] == "application/problem+json", context.response.headers
    payload = body(context)
    assert payload.get("status") == context.response.status_code, payload
    assert payload.get("type") == sub(context, problem_type), payload


@step("the response is a problem")
def generic_problem(context):
    assert context.response.status_code >= 400
    assert context.response.headers.get("Content-Type", "").split(";")[0] == "application/problem+json", context.response.headers
    if context.response.request.method == "HEAD":
        return
    assert body(context).get("status") == context.response.status_code, body(context)


@step('the response problem title is "{title}"')
def problem_title(context, title):
    assert body(context).get("title") == sub(context, title), body(context)


@step('the response problem detail is "{detail}"')
def problem_detail(context, detail):
    assert body(context).get("detail") == sub(context, detail), body(context)


@step('the response problem detail contains "{detail}"')
def problem_detail_contains(context, detail):
    assert sub(context, detail) in body(context).get("detail", ""), body(context)


@step('the response content type is "{content_type}"')
def response_content_type(context, content_type):
    assert context.response.headers.get("Content-Type") == sub(context, content_type), context.response.headers


@step('the response JSON field "{path}" is "{value}"')
@step('the response JSON field "{path}" is {value:d}')
def json_field_equals(context, path, value):
    actual = field(body(context), sub(context, path))
    rendered = sub(context, value)
    try:
        expected = json.loads(rendered)
    except json.JSONDecodeError:
        expected = rendered
    assert actual == expected, f"{path}: expected {expected!r}, got {actual!r} in {body(context)!r}"


@step('the response JSON field "{path}" is true')
def json_field_true(context, path):
    json_field_equals(context, path, "true")


@step('the response JSON field "{path}" is false')
def json_field_false(context, path):
    json_field_equals(context, path, "false")


@step('the response JSON field "{path}" is null')
def json_field_null(context, path):
    json_field_equals(context, path, "null")


@step('the response JSON field "{path}" contains an empty array')
def json_field_empty_array(context, path):
    assert field(body(context), sub(context, path)) == [], body(context)


@step('the response JSON field "{path}" has {count:d} entries')
def json_field_entries(context, path, count):
    assert len(field(body(context), sub(context, path))) == count, body(context)


@step('the response JSON field "{path}" has a value')
def json_field_present(context, path):
    value = field(body(context), sub(context, path))
    assert value is not None, body(context)


@step('the response JSON field "{path}" has no value')
def json_field_absent(context, path):
    payload = body(context)
    parts = sub(context, path).split(".")
    target = payload
    for part in parts[:-1]:
        target = target[part]
    assert parts[-1] not in target, payload


@step('the response JSON field "{path}" has no link')
def json_field_no_link(context, path):
    try:
        value = field(body(context), sub(context, path))
    except KeyError:
        return
    assert value is None, body(context)


@step('the response JSON field "{path}" has a value matching "{pattern}"')
def json_field_matches(context, path, pattern):
    assert re.fullmatch(sub(context, pattern), str(field(body(context), sub(context, path)))), body(context)


@step('the response header "{header}" is "{value}"')
def response_header(context, header, value):
    assert context.response.headers.get(header) == sub(context, value), context.response.headers


@step('the response header "{header}" contains "{value}"')
def response_header_contains(context, header, value):
    assert sub(context, value) in context.response.headers.get(header, ""), context.response.headers


@step('the response header "{header}" is present')
def response_header_present(context, header):
    assert context.response.headers.get(header), context.response.headers


@step('the response header "{header}" is absent')
def response_header_absent(context, header):
    assert context.response.headers.get(header) is None, context.response.headers


@step("the response body is empty")
def response_body_empty(context):
    assert context.response.content == b"", context.response.text[:500]


@step("the response has {count:d} issues")
def response_issue_count(context, count):
    assert len(issues(context)) == count, issues(context)


@step('the response has an issue in "{location}" named "{issue_name}"')
def response_has_issue(context, location, issue_name):
    find_issue(context, issue_name, sub(context, location))


@step('the response has one issue in "{location}" named "{issue_name}"')
def response_has_one_issue(context, location, issue_name):
    issue_name = sub(context, issue_name)
    matches = [issue for issue in issues(context) if issue.get("name") == issue_name and issue.get("in") == sub(context, location)]
    assert len(issues(context)) == 1, issues(context)
    assert len(matches) == 1, issues(context)


@step('the issue named "{issue_name}" has detail "{detail}"')
def issue_detail(context, issue_name, detail):
    assert find_issue(context, issue_name).get("detail") == sub(context, detail), issues(context)


@step('the issue named "{issue_name}" has detail containing "{detail}"')
def issue_detail_contains(context, issue_name, detail):
    assert sub(context, detail) in find_issue(context, issue_name).get("detail", ""), issues(context)


@step('the issue named "{issue_name}" has location "{location}"')
def issue_location(context, issue_name, location):
    assert find_issue(context, issue_name).get("location") == sub(context, location), issues(context)


@step('the issue named "{issue_name}" has type "{issue_type}" and is in "{location}"')
def issue_type_and_input(context, issue_name, issue_type, location):
    issue = find_issue(context, issue_name)
    assert issue.get("type") == sub(context, issue_type), issue
    assert issue.get("in") == sub(context, location), issue


@step('the issue named "{issue_name}" has location containing "{location}"')
def issue_location_contains(context, issue_name, location):
    assert sub(context, location) in find_issue(context, issue_name).get("location", ""), issues(context)


@step('the issue at index {index:d} has location containing "{location}"')
def issue_at_location(context, index, location):
    assert sub(context, location) in issues(context)[index].get("location", ""), issues(context)[index]


@step('no issue location contains "{location}"')
def no_issue_location(context, location):
    assert all(sub(context, location) not in issue.get("location", "") for issue in issues(context))


@step('the response issue details contain "{details}"')
def response_issue_details(context, details):
    actual = [issue.get("detail") for issue in issues(context)]
    for detail in details.split("|"):
        assert sub(context, detail.strip()) in actual, actual


@step('the response has validation warning with code "{code}"')
def response_warning_code(context, code):
    warnings = body(context).get("validationWarnings", [])
    assert any(warning.get("code") == code for warning in warnings), warnings


@step('the warning with code "{code}" has description "{description}"')
def warning_description(context, code, description):
    warnings = [warning for warning in body(context).get("validationWarnings", []) if warning.get("code") == code]
    assert len(warnings) == 1, warnings
    assert warnings[0].get("description") == sub(context, description), warnings


@step('the warning with code "{code}" has location "{location}"')
def warning_location(context, code, location):
    warnings = [warning for warning in body(context).get("validationWarnings", []) if warning.get("code") == code]
    assert len(warnings) == 1, warnings
    assert warnings[0].get("location") == sub(context, location), warnings


@step("the response has no validation warnings")
def no_warnings(context):
    assert body(context).get("validationWarnings") == [], body(context)


@step('the response items are named "{names}"')
def response_item_names(context, names):
    expected = [name(context, item.strip()) for item in names.split(",")]
    actual = [item.get("name") for item in body(context).get("items", [])]
    assert actual == expected, f"Expected {expected}, got {actual}"


@step('the response item "{item_name}" has status "{status}"')
def response_item_status(context, item_name, status):
    item_name = name(context, item_name)
    matches = [item for item in body(context).get("items", []) if item.get("name") == item_name]
    assert len(matches) == 1, body(context)
    assert matches[0].get("status") == sub(context, status), matches[0]


@step("the response item dates are distinct")
def response_item_dates_distinct(context):
    items = body(context).get("items", [])
    assert items, body(context)
    for field_name in ("creationDate", "lastUpdateDate"):
        values = [item[field_name] for item in items]
        assert len(set(values)) == len(values), (field_name, values)


@step("all external vocabulary pages are sorted by name")
def external_pages_sorted(context):
    payload = body(context)
    names = []
    visited = set()
    while True:
        names.extend(item["name"] for item in payload.get("items", []))
        next_link = payload.get("next")
        if next_link is None:
            break
        assert next_link not in visited, next_link
        visited.add(next_link)
        response = context.client.request("GET", next_link, user=context.user, token=context.token_override)
        assert response.status_code == 200, response.text[:500]
        payload = response.json()
    assert len(names) >= 3, names
    assert names == sorted(names), names


@step('the response items are sorted by name "{direction}"')
def response_sorted_names(context, direction):
    names = [item["name"] for item in body(context).get("items", [])]
    expected = sorted(names, reverse=direction == "descending")
    assert names == expected, names


@step('the response items are sorted by "{field_name}" "{direction}"')
def response_sorted_field(context, field_name, direction):
    items = body(context).get("items", [])
    wire_name = {"lastUpdated": "lastUpdateDate"}.get(field_name, field_name)
    values = [item[wire_name] for item in items]
    expected = sorted(values, reverse=direction == "descending")
    assert values == expected, (values, expected)
    for value in set(values):
        names = [item["name"] for item in items if item[wire_name] == value]
        assert names == sorted(names), names


@step("no vocabulary named {vocabulary_name} is listed")
def no_vocabulary(context, vocabulary_name):
    vocabulary_name = name(context, vocabulary_name)
    response = context.client.request("GET", "/vocabularies?" + urlencode({"name": vocabulary_name}), user="ga-admin")
    assert response.status_code == 200, response.text[:500]
    payload = response.json()
    assert payload.get("total") == 0 and payload.get("items") == [], payload


@step('the history of "{vocabulary_name}" matches the recorded history')
def history_unchanged(context, vocabulary_name):
    response = context.client.request(
        "GET", f"/vocabularies/{name(context, vocabulary_name)}/versions?pageSize=100", user="ga-admin"
    )
    assert response.status_code == 200
    assert response.json()["items"] == context.recorded_history, response.json()["items"]


@step('the vocabulary detail of "{vocabulary_name}" matches the recorded detail')
def vocabulary_detail_unchanged(context, vocabulary_name):
    response = context.client.request("GET", f"/vocabularies/{name(context, vocabulary_name)}", user="ga-admin")
    assert response.status_code == 200
    assert response.json() == context.recorded_vocabulary, response.json()


@step('the last update dates of "{vocabulary_name}" changed from the recorded values')
def last_update_dates_changed(context, vocabulary_name):
    vocabulary_name = name(context, vocabulary_name)
    vocabulary = context.client.request("GET", f"/vocabularies/{vocabulary_name}", user="ga-admin").json()
    history = context.client.request("GET", f"/vocabularies/{vocabulary_name}/versions?pageSize=100", user="ga-admin").json()["items"]
    old_versions = {item["version"]: item for item in context.recorded_history}
    assert vocabulary["lastUpdateDate"] != context.recorded_vocabulary["lastUpdateDate"]
    for item in history:
        if item["status"] != old_versions[item["version"]]["status"]:
            assert item["lastUpdateDate"] != old_versions[item["version"]]["lastUpdateDate"]
            assert item["lastUpdateDate"] == vocabulary["lastUpdateDate"]
        else:
            assert item["lastUpdateDate"] == old_versions[item["version"]]["lastUpdateDate"]


@step("the version creation dates changed from the recorded values")
def version_creation_dates_changed(context):
    vocabulary_name = context.recorded_vocabulary["name"]
    vocabulary = context.client.request("GET", f"/vocabularies/{vocabulary_name}", user="ga-admin").json()
    history = context.client.request("GET", f"/vocabularies/{vocabulary_name}/versions?pageSize=100", user="ga-admin").json()["items"]
    old_versions = {item["version"]: item for item in context.recorded_history}
    new_versions = [item for item in history if item["version"] not in old_versions]
    assert len(new_versions) == 1, history
    created = new_versions[0]
    changed_at = created["creationDate"]
    assert changed_at == context.response.json()["creationDate"]
    assert vocabulary["lastUpdateDate"] == changed_at, vocabulary
    assert vocabulary["lastUpdateDate"] != context.recorded_vocabulary["lastUpdateDate"]
    current_versions = {item["version"]: item for item in history}
    for version, old in old_versions.items():
        current = current_versions[version]
        if old["status"] == "ACTIVE":
            assert current["status"] == "DEPRECATED", current
            assert current["lastUpdateDate"] == changed_at, current
        else:
            assert current["lastUpdateDate"] == old["lastUpdateDate"], current


@step("the vocabulary PATCH changed only the vocabulary date")
def vocabulary_patch_dates_changed(context):
    vocabulary_name = context.recorded_vocabulary["name"]
    vocabulary = context.client.request("GET", f"/vocabularies/{vocabulary_name}", user="ga-admin").json()
    history = context.client.request("GET", f"/vocabularies/{vocabulary_name}/versions?pageSize=100", user="ga-admin").json()["items"]
    assert history == context.recorded_history, history
    assert vocabulary["lastUpdateDate"] != context.recorded_vocabulary["lastUpdateDate"], vocabulary
    assert vocabulary["lastUpdateDate"] == context.response.json()["lastUpdateDate"], vocabulary


@step('vocabulary "{vocabulary_name}" has vocabulary status "{status}"')
def vocabulary_status(context, vocabulary_name, status):
    response = context.client.request("GET", f"/vocabularies/{name(context, vocabulary_name)}", user="ga-admin")
    assert response.status_code == 200
    assert response.json().get("status") == status, response.json()


@step('version {version:d} of "{vocabulary_name}" has version status "{status}"')
def version_status(context, version, vocabulary_name, status):
    response = context.client.request(
        "GET", f"/vocabularies/{name(context, vocabulary_name)}/versions/{version}", user="ga-admin"
    )
    assert response.status_code == 200
    assert response.json().get("status") == status, response.json()


@step("the downloaded content equals the request file")
def download_equals_file(context):
    assert context.response.content == context.request_file


@step('the downloaded content contains "{text}"')
def download_contains(context, text):
    assert sub(context, text).encode() in context.response.content


@step("the response has no paging links")
def no_paging_links(context):
    payload = body(context)
    links = [key for key in ("self", "first", "prev", "next", "last") if payload.get(key) is not None]
    assert not links, payload


@step("the response page totals are consistent")
def page_totals(context):
    payload = body(context)
    page = payload["page"]
    page_size = payload["pageSize"]
    total = payload["total"]
    assert page >= 1 and 1 <= page_size <= 100
    assert payload["totalPages"] == math.ceil(total / page_size), payload
    assert len(payload.get("items", [])) <= page_size
    assert payload.get("self") and payload.get("first")
    if total == 0:
        assert payload.get("last") is None
        assert payload.get("prev") is None


@step("every paging link contains page and pageSize")
def paging_links_complete(context):
    payload = body(context)
    for link_name in ("self", "first", "prev", "next", "last"):
        link = payload.get(link_name)
        if link is None:
            continue
        query = dict(parse_qsl(urlsplit(link).query, keep_blank_values=True))
        assert query.get("page") == str(payload["page"] if link_name == "self" else query.get("page"))
        assert query.get("pageSize") == str(payload["pageSize"]), (link_name, link)
        assert query.get("page", "").isdigit(), (link_name, link)


@step('every paging link preserves "{parameter}" as "{value}"')
def paging_links_preserve(context, parameter, value):
    payload = body(context)
    for link_name in ("self", "first", "prev", "next", "last"):
        link = payload.get(link_name)
        if link is None:
            continue
        query = dict(parse_qsl(urlsplit(link).query, keep_blank_values=True))
        assert query.get(parameter) == sub(context, value), (link_name, link)


@step("the response took at most {seconds:f} seconds")
def response_within(context, seconds):
    assert context.elapsed <= seconds, context.elapsed


@step("all parallel responses have status {status:d}")
def parallel_all_status(context, status):
    actual = [response.status_code for response in context.parallel_responses]
    assert actual == [status] * len(actual), [(r.status_code, r.text[:500]) for r in context.parallel_responses]


@step("the parallel status responses have one 200 and one 409")
def parallel_status_outcome(context):
    actual = sorted(response.status_code for response in context.parallel_responses)
    assert actual == [200, 409], [(r.status_code, r.text[:500]) for r in context.parallel_responses]


@step("the parallel responses have one 201 and one 409")
def parallel_create_outcome(context):
    actual = sorted(response.status_code for response in context.parallel_responses)
    assert actual == [201, 409], [(r.status_code, r.text[:500]) for r in context.parallel_responses]


@step("all repeated token requests have status 401")
def repeated_token_status(context):
    assert [response.status_code for response in context.parallel_responses] == [401] * 12


@step("exactly one parallel response has status 503")
def parallel_one_503(context):
    actual = [response.status_code for response in context.parallel_responses]
    assert actual.count(503) == 1, actual
    assert all(status in (201, 503) for status in actual), actual


@step("the parallel 503 response has the upload slot problem")
def parallel_upload_slot_problem(context):
    responses = [response for response in context.parallel_responses if response.status_code == 503]
    assert len(responses) == 1
    response = responses[0]
    payload = response.json()
    assert response.headers.get("Content-Type", "").split(";")[0] == "application/problem+json"
    assert response.headers.get("Retry-After") == "5"
    assert payload.get("type") == "urn:problem-type:belgif:serviceUnavailable"
    assert payload.get("title") == "Service Unavailable"
    assert payload.get("detail") == "Too many uploads in progress. Retry later."


@step('the parallel version numbers are "{versions}"')
def parallel_version_numbers(context, versions):
    expected = sorted(int(item.strip()) for item in versions.split(","))
    actual = sorted(response.json()["version"] for response in context.parallel_responses)
    assert actual == expected, actual
    locations = [response.headers.get("Location") for response in context.parallel_responses]
    assert len(set(locations)) == len(locations), locations


@step('the stored version numbers of "{vocabulary_name}" are "{versions}"')
def stored_versions(context, vocabulary_name, versions):
    expected = sorted(int(item.strip()) for item in versions.split(","))
    response = context.client.request(
        "GET", f"/vocabularies/{name(context, vocabulary_name)}/versions?pageSize=100", user="ga-admin"
    )
    assert response.status_code == 200
    actual = sorted(item["version"] for item in response.json()["items"])
    assert actual == expected, actual
