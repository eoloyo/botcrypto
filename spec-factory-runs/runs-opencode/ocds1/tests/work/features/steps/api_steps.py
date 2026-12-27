import concurrent.futures
import http.client
import json
import os
import socket
import threading
import time
import uuid
from urllib.parse import parse_qs, urlsplit

from behave import given, step, then, when
from requests import Response
from requests.structures import CaseInsensitiveDict

from support.helpers import (
    assert_names,
    assert_problem,
    create_version,
    create_vocabulary,
    field,
    find_issue,
    fixture,
    name,
    namespace,
    pipe_values,
    register_external,
    render,
    response_json,
    set_version_status,
    set_vocabulary_status,
    turtle_bytes,
    valid_content,
)


def json_argument(context, text):
    rendered = render(context, text)
    try:
        return json.loads(rendered)
    except json.JSONDecodeError:
        return json.loads(json.loads('"' + rendered + '"'))


def perform(context, method, path, user=None, **kwargs):
    started = time.monotonic()
    context.response = context.api.request(
        method,
        render(context, path),
        user=user or context.user,
        token_override=context.token_override,
        headers=context.headers,
        **kwargs,
    )
    context.elapsed = time.monotonic() - started
    context.responses.append(context.response)
    return context.response


def wait_for_next_utc_second():
    time.sleep(1.05 - (time.time() % 1.0))


@step("the next UTC second starts")
def next_utc_second(context):
    wait_for_next_utc_second()


def multipart_body(parts):
    boundary = "----VocabularyTestBoundary7MA4YWxkTrZu0gW"
    chunks = []
    for part in parts:
        chunks.append(("--" + boundary + "\r\n").encode())
        disposition = 'Content-Disposition: form-data; name="' + part["name"] + '"'
        if part.get("file"):
            disposition += '; filename="' + part.get("filename", "vocabulary.ttl") + '"'
        chunks.append((disposition + "\r\n").encode())
        if part.get("file"):
            chunks.append(("Content-Type: " + part.get("content_type", "text/turtle") + "\r\n").encode())
        chunks.append(b"\r\n")
        value = part["value"]
        chunks.append(value if isinstance(value, bytes) else str(value).encode())
        chunks.append(b"\r\n")
    chunks.append(("--" + boundary + "--\r\n").encode())
    return b"".join(chunks), "multipart/form-data; boundary=" + boundary


def record_raw_response(context, raw, url, started):
    content = raw.read()
    response = Response()
    response.status_code = raw.status
    response.reason = raw.reason
    response.url = url
    response.headers = CaseInsensitiveDict(raw.getheaders())
    response.encoding = raw.headers.get_content_charset()
    response._content = content
    response.raw = raw
    context.response = response
    context.elapsed = time.monotonic() - started
    context.responses.append(response)
    return response


def send_raw_payload(context, payload, url, method="GET"):
    parsed = urlsplit(context.api.base_url)
    port = parsed.port or (443 if parsed.scheme == "https" else 80)
    item = socket.create_connection((parsed.hostname, port), timeout=10)
    try:
        item.sendall(payload)
        item.settimeout(20)
        started = time.monotonic()
        raw = http.client.HTTPResponse(item, method=method)
        raw.begin()
        return record_raw_response(context, raw, url, started)
    finally:
        item.close()


def send_raw_method(context, method, path, user):
    parsed = urlsplit(context.api.base_url)
    port = parsed.port or (443 if parsed.scheme == "https" else 80)
    path = render(context, path)
    target = parsed.path.rstrip("/") + "/" + path.lstrip("/")
    headers = [
        method.upper() + " " + target + " HTTP/1.1",
        "Host: " + parsed.hostname + ":" + str(port),
    ]
    if user != "none":
        token = "definitely-not-a-valid-token" if user == "invalid" else context.api.token(user)[0]
        headers.append("Authorization: Bearer " + token)
    restricted = {"host", "authorization", "content-length", "connection"}
    for header, value in context.headers.items():
        if header.lower() not in restricted:
            headers.append(header + ": " + str(value))
    headers.extend(["Connection: close", "", ""])
    url = parsed.scheme + "://" + parsed.netloc + target
    return send_raw_payload(context, "\r\n".join(headers).encode(), url)


def send_raw_get(context, path, user):
    return send_raw_method(context, "GET", path, user)


def file_value(context, value, key):
    if value.startswith("fixture:"):
        return fixture(value.split(":", 1)[1])
    if value.startswith("turtle:"):
        return turtle_bytes(context, key, int(value.split(":", 1)[1]))
    if value.startswith("bytes:"):
        return b"x" * int(value.split(":", 1)[1])
    if value == "empty":
        return b""
    return render(context, value).encode()


@given('I am authenticated as "{user}"')
def authenticated(context, user):
    context.user = user


@given("I am not authenticated")
def not_authenticated(context):
    context.user = "none"


@given('the Accept header is "{value}"')
def accept_header(context, value):
    context.headers["Accept"] = render(context, value)


@given("the client sends no Accept header")
def no_accept_header(context):
    context.headers.pop("Accept", None)


@given('the client sends header "{header}" with value "{value}"')
def client_header(context, header, value):
    context.headers[header] = render(context, value)


@given('a vocabulary "{key}" with description "{description}" and changelog "{changelog}"')
def given_vocabulary(context, key, description, changelog):
    create_vocabulary(context, key, description, changelog)


@given('vocabulary "{key}" has a new version with description "{description}" and changelog "{changelog}"')
def given_version(context, key, description, changelog):
    create_version(context, key, description, changelog)


@given('vocabularies "{first}" and "{second}" share a creation second and "{third}" is created later')
def tied_creation_seconds(context, first, second, third):
    for _ in range(20):
        context.run_id = uuid.uuid4().hex[:12]
        context.names = {}
        context.created_versions = {}
        context.uploads = {}
        create_vocabulary(context, first)
        create_vocabulary(context, second)
        first_date = context.created_versions[first][0]["creationDate"]
        second_date = context.created_versions[second][0]["creationDate"]
        if first_date == second_date:
            break
    else:
        raise AssertionError("Could not create a same-second pair in 20 attempts")
    wait_for_next_utc_second()
    create_vocabulary(context, third)
    assert context.created_versions[third][0]["creationDate"] > second_date


@given('vocabulary "{key}" has status "{status}"')
def given_vocabulary_status(context, key, status):
    set_vocabulary_status(context, key, status)


@given('version "{version}" of vocabulary "{key}" has status "{status}"')
def given_version_status(context, version, key, status):
    set_version_status(context, key, int(version), status)


@given('an external vocabulary "{key}" with namespace "{namespace_uri}" and aliases "{aliases}"')
def given_external_aliases(context, key, namespace_uri, aliases):
    register_external(context, key, namespace_uri, pipe_values(context, aliases))


@given('an external vocabulary "{key}" with namespace "{namespace_uri}"')
def given_external(context, key, namespace_uri):
    register_external(context, key, namespace_uri)


@when('I create vocabulary "{key}" with description "{description}" and changelog "{changelog}" and valid content')
def create_valid_vocabulary(context, key, description, changelog):
    context.response = create_vocabulary(context, key, description, changelog)
    context.responses.append(context.response)


@when('I create vocabulary "{key}" with description "{description}" and changelog "{changelog}" and this content')
def create_vocabulary_content(context, key, description, changelog):
    content = render(context, context.text).encode()
    parts = [
        {"name": "name", "value": name(context, key)},
        {"name": "description", "value": render(context, description)},
        {"name": "changelog", "value": render(context, changelog)},
        {"name": "vocabularyFile", "value": content, "file": True},
    ]
    body, content_type = multipart_body(parts)
    headers = dict(context.headers)
    headers["Content-Type"] = content_type
    context.headers = headers
    perform(context, "POST", "/vocabularies", data=body)
    context.last_multipart["vocabularyFile"] = content
    if context.response.status_code == 201:
        context.uploads[(key, 1)] = content
        context.created_versions.setdefault(key, []).append(response_json(context.response))


@when('I create a new version of vocabulary "{key}" with description "{description}" and changelog "{changelog}" and valid content')
def create_valid_version(context, key, description, changelog):
    context.response = create_version(context, key, description, changelog)
    context.responses.append(context.response)


@when('I create a new version of vocabulary "{key}" with description "{description}" and changelog "{changelog}" and this content')
def create_version_content(context, key, description, changelog):
    content = render(context, context.text).encode()
    parts = [
        {"name": "description", "value": render(context, description)},
        {"name": "changelog", "value": render(context, changelog)},
        {"name": "vocabularyFile", "value": content, "file": True},
    ]
    body, content_type = multipart_body(parts)
    headers = dict(context.headers)
    headers["Content-Type"] = content_type
    context.headers = headers
    perform(context, "POST", "/vocabularies/" + name(context, key) + "/versions", data=body)
    context.last_multipart["vocabularyFile"] = content
    if context.response.status_code == 201:
        body_json = response_json(context.response)
        context.uploads[(key, body_json["version"])] = content
        context.created_versions.setdefault(key, []).append(body_json)


@when('I send "{method}" to "{path}" with JSON "{json_text}" as "{user}"')
def send_json(context, method, path, json_text, user):
    perform(context, method, path, user, json=json_argument(context, json_text))


@when('I send "{method}" to "{path}" with this JSON as "{user}"')
def send_json_docstring(context, method, path, user):
    perform(context, method, path, user, json=json.loads(render(context, context.text)))


@when('I send "{method}" to "{path}" with content type "{content_type}" and body "{body}" as "{user}"')
def send_raw(context, method, path, content_type, body, user):
    headers = dict(context.headers)
    headers["Content-Type"] = render(context, content_type)
    context.headers = headers
    perform(context, method, path, user, data=render(context, body).encode())


@when('I send "{method}" to "{path}" with this body and content type "{content_type}" as "{user}"')
def send_raw_docstring(context, method, path, content_type, user):
    headers = dict(context.headers)
    headers["Content-Type"] = render(context, content_type)
    context.headers = headers
    perform(context, method, path, user, data=render(context, context.text).encode())


@when('I send multipart "{method}" to "{path}" as "{user}" with fields')
def send_multipart(context, method, path, user):
    rows = list(context.table)
    values = {row.cells[0]: row.cells[1] for row in rows}
    key = values.get("name", "Upload")
    if key.startswith("{") and key.endswith("}"):
        key = key[1:-1]
    parts = []
    for row in rows:
        field_name, value = row.cells[0], row.cells[1]
        if field_name == "vocabularyFile":
            content_type = "text/turtle"
            if value.startswith("media:"):
                _, content_type, value = value.split(":", 2)
            content = file_value(context, value, key)
            context.last_multipart["vocabularyFile"] = content
            parts.append({"name": field_name, "value": content, "file": True, "content_type": content_type})
        elif value.startswith("bytes:"):
            parts.append({"name": render(context, field_name), "value": b"x" * int(value.split(":", 1)[1])})
        else:
            parts.append({"name": render(context, field_name), "value": render(context, value)})
    body, content_type = multipart_body(parts)
    headers = dict(context.headers)
    headers["Content-Type"] = content_type
    context.headers = headers
    perform(context, method, path, user, data=body)


@when('I create vocabulary "{key}" with "{count}" duplicate label errors')
def create_duplicate_labels(context, key, count):
    count = int(count)
    lines = [
        "@prefix ex: <" + namespace(context, key) + "> .",
        "@prefix skos: <http://www.w3.org/2004/02/skos/core#> .",
    ]
    for index in range(count):
        lines.append('ex:s' + str(index) + ' skos:prefLabel "first", "second" .')
    content = ("\n".join(lines) + "\n").encode()
    body, content_type = multipart_body([
        {"name": "name", "value": name(context, key)},
        {"name": "description", "value": "Duplicate labels"},
        {"name": "changelog", "value": "Initial version."},
        {"name": "vocabularyFile", "value": content, "file": True},
    ])
    headers = dict(context.headers)
    headers["Content-Type"] = content_type
    context.headers = headers
    perform(context, "POST", "/vocabularies", data=body)


@when('I send an external search JSON body of "{size}" bytes as "{user}"')
def send_sized_external_search(context, size, user):
    size = int(size)
    prefix = '{"namespaceUri":"https://example.com/'
    suffix = '"}'
    body = (prefix + "a" * (size - len(prefix) - len(suffix)) + suffix).encode()
    assert len(body) == size
    headers = dict(context.headers)
    headers["Content-Type"] = "application/json"
    context.headers = headers
    perform(context, "POST", "/external-vocabulary/searches", user, data=body)


@when('I send a multipart request with "{count}" parts to "{path}" as "{user}"')
def send_many_parts(context, count, path, user):
    parts = [{"name": "part" + str(index), "value": "value"} for index in range(int(count))]
    body, content_type = multipart_body(parts)
    headers = dict(context.headers)
    headers["Content-Type"] = content_type
    context.headers = headers
    perform(context, "POST", path, user, data=body)


@when('I send a multipart request with 65 parts and a body over 6 MB to "{path}" as "{user}"')
def send_large_many_parts(context, path, user):
    parts = [{"name": "vocabularyFile", "value": turtle_bytes(context, "Large", 5 * 1024 * 1024), "file": True}]
    parts.extend({"name": "part" + str(index), "value": b"x" * 20000} for index in range(64))
    body, content_type = multipart_body(parts)
    assert len(body) > 6 * 1024 * 1024
    headers = dict(context.headers)
    headers["Content-Type"] = content_type
    context.headers = headers
    perform(context, "POST", path, user, data=body)


@when('I create "{count}" new versions of vocabulary "{key}" in parallel')
def create_parallel_versions(context, count, key):
    count = int(count)
    barrier = threading.Barrier(count)

    def create(index):
        barrier.wait()
        return context.api.request(
            "POST",
            "/vocabularies/" + name(context, key) + "/versions",
            user="ga-admin",
            data={"description": "Parallel " + str(index), "changelog": "Parallel change " + str(index)},
            files={"vocabularyFile": ("vocabulary.ttl", valid_content(context, key, marker="parallel-" + str(index)), "text/turtle")},
            headers=context.headers,
            timeout=context.api.timeout,
        )

    with concurrent.futures.ThreadPoolExecutor(max_workers=count) as executor:
        context.responses = list(executor.map(create, range(count)))
    context.response = context.responses[0]


@when('I create vocabulary "{key}" twice in parallel with different name case')
def create_parallel_duplicate(context, key):
    barrier = threading.Barrier(2)
    vocabulary_name = name(context, key)

    def create(vocabulary_name_value):
        barrier.wait()
        return context.api.request(
            "POST",
            "/vocabularies",
            user="ga-admin",
            data={"name": vocabulary_name_value, "description": "Concurrent", "changelog": "Initial version."},
            files={"vocabularyFile": ("vocabulary.ttl", valid_content(context, key), "text/turtle")},
            headers=context.headers,
            timeout=context.api.timeout,
        )

    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as executor:
        context.responses = list(executor.map(create, [vocabulary_name, vocabulary_name.upper()]))
    context.response = context.responses[0]


@when('I patch vocabulary "{key}" to status "{status}" twice in parallel')
def patch_parallel(context, key, status):
    barrier = threading.Barrier(2)

    def patch(_):
        barrier.wait()
        return context.api.request(
            "PATCH",
            "/vocabularies/" + name(context, key),
            user="ga-admin",
            json={"status": status},
            headers=context.headers,
            timeout=context.api.timeout,
        )

    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as executor:
        context.responses = list(executor.map(patch, range(2)))
    context.response = context.responses[0]


def occupy_slots(context, user, fifth_size=6291456, fifth_content_type="multipart/form-data; boundary=slow"):
    parsed = urlsplit(context.api.base_url)
    port = parsed.port or (443 if parsed.scheme == "https" else 80)
    sockets = []

    def close_sockets():
        for item in sockets:
            try:
                item.close()
            except Exception:
                pass

    def send_raw(raw_user, content_type, content_length, read_response):
        item = socket.create_connection((parsed.hostname, port), timeout=10)
        sockets.append(item)
        path = parsed.path.rstrip("/") + "/vocabularies"
        headers = [
            "POST " + path + " HTTP/1.1",
            "Host: " + parsed.hostname + ":" + str(port),
        ]
        if raw_user != "none":
            token = "definitely-not-a-valid-token" if raw_user == "invalid" else context.api.token(raw_user)[0]
            headers.append("Authorization: Bearer " + token)
        restricted = {"host", "authorization", "content-type", "content-length", "connection"}
        if read_response:
            for header, value in context.headers.items():
                if header.lower() not in restricted:
                    headers.append(header + ": " + str(value))
        headers.extend([
            "Content-Type: " + content_type,
            "Content-Length: " + str(content_length),
            "Connection: close",
            "",
            "",
        ])
        payload = "\r\n".join(headers).encode()
        if not read_response:
            payload += b"--slow\r\n"
        item.sendall(payload)
        if not read_response:
            return None
        item.settimeout(20)
        started = time.monotonic()
        raw = http.client.HTTPResponse(item, method="POST")
        raw.begin()
        content = raw.read()
        response = Response()
        response.status_code = raw.status
        response.reason = raw.reason
        response.url = context.api.base_url + "/vocabularies"
        response.headers = CaseInsensitiveDict(raw.getheaders())
        response.encoding = raw.headers.get_content_charset()
        response._content = content
        response.raw = raw
        context.response = response
        context.elapsed = time.monotonic() - started
        context.responses.append(response)
        return response

    context.cleanups.append(close_sockets)
    try:
        for _ in range(4):
            send_raw("ga-admin", "multipart/form-data; boundary=slow", 6291456, False)
        time.sleep(1)
        send_raw(user, fifth_content_type, fifth_size, True)
    finally:
        close_sockets()


@when("four upload slots are occupied and I send a fifth create request")
def occupy_upload_slots(context):
    occupy_slots(context, "ga-admin")


@when('four upload slots are occupied and I send a fifth create request as "{user}"')
def occupy_upload_slots_as(context, user):
    occupy_slots(context, user)


@when("four upload slots are occupied and I send a fifth JSON create request")
def occupy_upload_slots_json(context):
    occupy_slots(context, "ga-admin", fifth_content_type="application/json")


@when("four upload slots are occupied and I send an over-6 MB fifth create request")
def occupy_upload_slots_large(context):
    occupy_slots(context, "ga-admin", 6291457)


@when('I send a raw "GET" request to "{path}" as "{user}"')
def send_raw_get_step(context, path, user):
    send_raw_get(context, path, user)


@when('I send a raw GET request with a control character in the path as "{user}"')
def send_control_character_path(context, user):
    send_raw_get(context, "/vocabularies/Control\x01Character", user)


@when("I send a malformed HTTP request")
def send_malformed_http(context):
    parsed = urlsplit(context.api.base_url)
    payload = ("THIS IS NOT HTTP\r\nHost: " + parsed.netloc + "\r\n\r\n").encode()
    send_raw_payload(context, payload, context.api.base_url)


@when('I send a GET request with a very long URL as "{user}"')
def send_long_url(context, user):
    maximum = int(os.getenv("TEST_URL_PROBE_LIMIT", "1000000"))
    if maximum < 1:
        raise ValueError("TEST_URL_PROBE_LIMIT must be positive")
    size = min(64, maximum)
    while True:
        response = perform(context, "GET", "/vocabularies?name=" + "A" * size, user)
        if response.status_code == 414:
            return
        if size >= maximum:
            break
        size = min(size * 2, maximum)
    raise AssertionError("No 414 before TEST_URL_PROBE_LIMIT=" + str(maximum) + "; last status " + str(response.status_code))


@when('I send a GET request with a very large header as "{user}"')
def send_large_header(context, user):
    maximum = int(os.getenv("TEST_HEADER_PROBE_LIMIT", "1000000"))
    if maximum < 1:
        raise ValueError("TEST_HEADER_PROBE_LIMIT must be positive")
    size = min(1024, maximum)
    while True:
        context.headers["X-Large-Test-Header"] = "x" * size
        response = perform(context, "GET", "/vocabularies?name=NoMatch", user)
        if response.status_code == 431:
            return
        if size >= maximum:
            break
        size = min(size * 2, maximum)
    raise AssertionError("No 431 before TEST_HEADER_PROBE_LIMIT=" + str(maximum) + "; last status " + str(response.status_code))


@when('I send too many query parameters as "{user}"')
def send_too_many_parameters(context, user):
    maximum = int(os.getenv("TEST_PARAMETER_PROBE_LIMIT", "65536"))
    if maximum < 1:
        raise ValueError("TEST_PARAMETER_PROBE_LIMIT must be positive")
    count = min(16, maximum)
    while True:
        query = "&".join("p" + str(index) + "=v" for index in range(count))
        response = perform(context, "GET", "/vocabularies?" + query, user)
        try:
            body = response_json(response)
        except AssertionError:
            body = {}
        if response.status_code == 400 and body.get("type") == "urn:problem-type:belgif:badRequest" and not body.get("issues"):
            return
        if count >= maximum:
            break
        count = min(count * 2, maximum)
    raise AssertionError("No parameter-count 400 before TEST_PARAMETER_PROBE_LIMIT=" + str(maximum) + "; last status " + str(response.status_code))


@when('I send a multipart request above 7 MB to "{path}" as "{user}"')
def send_above_seven_mb(context, path, user):
    parts = [
        {"name": "vocabularyFile", "value": turtle_bytes(context, "Huge", 5 * 1024 * 1024), "file": True},
        {"name": "padding", "value": b"x" * (2 * 1024 * 1024 + 1)},
    ]
    body, content_type = multipart_body(parts)
    assert len(body) > 7 * 1024 * 1024
    headers = dict(context.headers)
    headers["Content-Type"] = content_type
    context.headers = headers
    perform(context, "POST", path, user, data=body)


@then('the response status is "{status}"')
def response_status(context, status):
    assert context.response.status_code == int(status), (context.response.status_code, context.response.text[:2000])


@then('all parallel responses have status "{status}"')
def parallel_status(context, status):
    actual = [response.status_code for response in context.responses]
    assert actual == [int(status)] * len(actual), [(item.status_code, item.text[:500]) for item in context.responses]


@then('the parallel response statuses are "{statuses}"')
def parallel_statuses(context, statuses):
    expected = sorted(int(item) for item in statuses.split("|"))
    actual = sorted(response.status_code for response in context.responses)
    assert actual == expected, [(item.status_code, item.text[:500]) for item in context.responses]


@then('the response content type is "{content_type}"')
def response_content_type(context, content_type):
    actual = context.response.headers.get("Content-Type", "").split(";")[0].strip()
    assert actual == content_type, context.response.headers


@then('the download content type is exactly "{content_type}"')
def download_content_type(context, content_type):
    assert context.response.headers.get("Content-Type") == content_type, context.response.headers


@then('the problem type is "{problem_type}"')
def problem_type(context, problem_type):
    assert_problem(context.response, problem_type=render(context, problem_type))


@then('the problem title is "{title}"')
def problem_title(context, title):
    assert_problem(context.response, title=render(context, title))


@then('the problem detail is "{detail}"')
def problem_detail(context, detail):
    body = response_json(context.response)
    assert body.get("detail") == render(context, detail), body


@then('the problem detail starts with "{detail}"')
def problem_detail_starts(context, detail):
    body = response_json(context.response)
    assert body.get("detail", "").startswith(render(context, detail)), body


@then("the problem has no issues")
def problem_no_issues(context):
    body = response_json(context.response)
    assert not body.get("issues"), body


@then('the problem has "{count}" issues')
def problem_issue_count(context, count):
    body = response_json(context.response)
    assert len(body.get("issues", [])) == int(count), body


@then('the problem has no issue with location "{location}"')
def problem_no_issue_location(context, location):
    body = response_json(context.response)
    expected = render(context, location)
    assert all(issue.get("location") != expected for issue in body.get("issues", [])), body


@then('the duplicate-label issues for vocabulary "{key}" run from "{first}" through "{last}" in file order')
def duplicate_label_issue_order(context, key, first, last):
    start = int(first[1:])
    end = int(last[1:])
    expected = ["resource '<" + namespace(context, key) + "s" + str(index) + ">', language 'none'" for index in range(start, end + 1)]
    actual = [issue.get("location") for issue in response_json(context.response).get("issues", [])]
    assert actual == expected, (actual[:3], actual[-3:], len(actual))


@then('the problem has one issue with in "{location}" and name "{issue_name}"')
def problem_one_issue(context, location, issue_name):
    body = response_json(context.response)
    issues = body.get("issues", [])
    assert len(issues) == 1, body
    context.issue = find_issue(body, render(context, location), render(context, issue_name))


@then('the problem has an issue with in "{location}", name "{issue_name}" and detail "{detail}"')
def problem_issue_detail(context, location, issue_name, detail):
    context.issue = find_issue(response_json(context.response), render(context, location), render(context, issue_name), render(context, detail))


@then('the problem has an issue with in "{location}", name "{issue_name}" and location "{issue_location}"')
def problem_issue_location(context, location, issue_name, issue_location):
    body = response_json(context.response)
    context.issue = find_issue(body, render(context, location), render(context, issue_name))
    assert context.issue.get("location") == render(context, issue_location), context.issue


def current_issue(context):
    if context.issue is None:
        issues = response_json(context.response).get("issues", [])
        assert issues, response_json(context.response)
        context.issue = issues[0]
    return context.issue


@then('the issue detail is "{detail}"')
def issue_detail(context, detail):
    issue = current_issue(context)
    assert issue.get("detail") == render(context, detail), issue


@then('the issue detail starts with "{detail}"')
def issue_detail_starts(context, detail):
    issue = current_issue(context)
    assert issue.get("detail", "").startswith(render(context, detail)), issue


@then('the issue location is "{location}"')
def issue_location(context, location):
    issue = current_issue(context)
    assert issue.get("location") == render(context, location), issue


@then("the issue location is a line with an optional column")
def issue_line_column(context):
    issue = current_issue(context)
    location = issue.get("location", "")
    line, separator, column = location.partition(", column ")
    assert line.startswith("line ") and line[5:].isdigit(), issue
    assert not separator or column.isdigit(), issue


@then('the issue type is "{issue_type}"')
def issue_type(context, issue_type):
    issue = current_issue(context)
    assert issue.get("type") == issue_type, issue


@then('the problem issue details include "{details}"')
def issue_details_include(context, details):
    actual = {issue.get("detail") for issue in response_json(context.response).get("issues", [])}
    expected = set(pipe_values(context, details))
    assert expected <= actual, (expected, actual)


@then('the response field "{path}" is "{value}"')
def response_field(context, path, value):
    actual = field(response_json(context.response), path)
    assert actual == render(context, value), (path, actual, render(context, value))


@then('the response field "{path}" is the integer "{value}"')
def response_integer(context, path, value):
    actual = field(response_json(context.response), path)
    assert type(actual) is int and actual == int(render(context, value)), (path, actual)


@then('the response field "{path}" is the boolean "{value}"')
def response_boolean(context, path, value):
    actual = field(response_json(context.response), path)
    expected = render(context, value).lower() == "true"
    assert type(actual) is bool and actual == expected, (path, actual)


@then('the response field "{path}" is the list "{value}"')
def response_list(context, path, value):
    actual = field(response_json(context.response), path)
    assert actual == pipe_values(context, value), (path, actual)


@then('the response field "{path}" is an empty array')
def response_empty_array(context, path):
    actual = field(response_json(context.response), path)
    assert actual == [], (path, actual)


@then('the response does not contain the field "{path}"')
def response_no_field(context, path):
    body = response_json(context.response)
    assert path not in body, body


@then('the response header "{header}" is "{value}"')
def response_header(context, header, value):
    assert context.response.headers.get(header) == render(context, value), context.response.headers


@then('the response header "{header}" is present')
def response_header_present(context, header):
    assert context.response.headers.get(header), context.response.headers


@then("the response items are empty")
def response_items_empty(context):
    assert response_json(context.response).get("items") == [], response_json(context.response)


@then("the response has no items field")
def response_no_items(context):
    assert "items" not in response_json(context.response), response_json(context.response)


@then('the list item names are "{names}"')
def list_item_names(context, names):
    assert_names(context.response, pipe_values(context, names))


@then('the version numbers are "{versions}"')
def version_numbers(context, versions):
    body = response_json(context.response)
    actual = [str(item["version"]) for item in body.get("items", [])]
    assert actual == versions.split("|"), (actual, versions)


@then('the parallel version numbers are "{versions}"')
def parallel_version_numbers(context, versions):
    actual = sorted(response_json(response)["version"] for response in context.responses)
    assert actual == [int(item) for item in versions.split("|")], actual


@then('the list item "{key}" has version "{version}" and status "{status}"')
def list_item_version_status(context, key, version, status):
    body = response_json(context.response)
    item = next(item for item in body["items"] if item["name"] == name(context, key))
    assert item["version"] == int(version), item
    assert item["status"] == status, item


@then('the search results are "{results}"')
def search_results(context, results):
    expected = []
    for value in results.split("|"):
        key, version, latest, status = value.split(":")
        expected.append((name(context, key), int(version), latest == "true", status))
    actual = [(item["name"], item["version"], item["latest"], item["status"]) for item in response_json(context.response).get("items", [])]
    assert actual == expected, (actual, expected)


@then('the result count is "{count}"')
def result_count(context, count):
    body = response_json(context.response)
    assert len(body.get("items", [])) == int(count), body
    assert body.get("total") == int(count), body


@then("the response has no paging links")
def no_paging_links(context):
    body = response_json(context.response)
    assert not ({"self", "first", "prev", "next", "last"} & set(body)), body


@then('the paging link "{relation}" is "{value}"')
def paging_link(context, relation, value):
    body = response_json(context.response)
    assert body.get(relation) == render(context, value), body


@then('the paging link "{relation}" is present')
def paging_link_present(context, relation):
    body = response_json(context.response)
    assert body.get(relation), body


@then('the paging link "{relation}" is absent')
def paging_link_absent(context, relation):
    body = response_json(context.response)
    assert relation not in body or body[relation] is None, body


@then('the paging link "{relation}" contains "{value}"')
def paging_link_contains(context, relation, value):
    body = response_json(context.response)
    assert render(context, value) in body.get(relation, ""), body


@then('the paging link "{relation}" points to page "{page}"')
def paging_link_page(context, relation, page):
    body = response_json(context.response)
    query = parse_qs(urlsplit(body[relation]).query)
    assert query.get("page") == [page], body


@then("every paging link contains page and pageSize")
def paging_links_complete(context):
    body = response_json(context.response)
    for relation in ("self", "first", "prev", "next", "last"):
        if body.get(relation):
            query = parse_qs(urlsplit(body[relation]).query)
            assert query.get("page") and query.get("pageSize"), (relation, body)


@then('the list is sorted by "{sort_field}" "{direction}" with name ties')
def list_sorted(context, sort_field, direction):
    items = response_json(context.response)["items"]
    wire_field = "lastUpdateDate" if sort_field == "lastUpdated" else sort_field
    groups = {}
    for item in items:
        groups.setdefault(item[wire_field], []).append(item["name"])
    values = sorted(groups, reverse=direction == "descending")
    expected = []
    for value in values:
        expected.extend(sorted(groups[value]))
    actual = [item["name"] for item in items]
    assert actual == expected, (actual, expected)


@then('the version list is sorted by "{sort_field}" "{direction}" with version descending ties')
def versions_sorted(context, sort_field, direction):
    items = response_json(context.response)["items"]
    wire_field = "creationDate" if sort_field == "creationDate" else sort_field
    if sort_field == "name":
        assert [item["version"] for item in items] == sorted((item["version"] for item in items), reverse=True), items
        return
    groups = {}
    for item in items:
        groups.setdefault(item[wire_field], []).append(item["version"])
    values = sorted(groups, reverse=direction == "descending")
    expected = []
    for value in values:
        expected.extend(sorted(groups[value], reverse=True))
    actual = [item["version"] for item in items]
    assert actual == expected, (actual, expected)


@then('the response has "{count}" validation warnings')
def validation_warning_count(context, count):
    body = response_json(context.response)
    assert len(body.get("validationWarnings", [])) == int(count), body


@then('the response has a validation warning with code "{code}", description "{description}" and location "{location}"')
def validation_warning(context, code, description, location):
    warnings = response_json(context.response).get("validationWarnings", [])
    expected = {"code": code, "description": render(context, description), "location": render(context, location)}
    assert any(all(item.get(key) == value for key, value in expected.items()) for item in warnings), (expected, warnings)


@then('the response has a validation warning with code "{code}" and location "{location}"')
def validation_warning_code_location(context, code, location):
    warnings = response_json(context.response).get("validationWarnings", [])
    expected = {"code": code, "location": render(context, location)}
    assert any(all(item.get(key) == value for key, value in expected.items()) for item in warnings), warnings


@then('every validation warning code is in "{codes}"')
def validation_warning_codes(context, codes):
    warnings = response_json(context.response).get("validationWarnings", [])
    assert all(item.get("code") in codes.split("|") for item in warnings), warnings


@then('the validation warnings are not present in the stored version for vocabulary "{key}" version "{version}"')
def warnings_not_stored(context, key, version):
    response = context.api.request("GET", "/vocabularies/" + name(context, key) + "/versions/" + version, user="ga-viewer")
    assert response.status_code == 200, response.text
    assert "validationWarnings" not in response_json(response), response_json(response)


@then('vocabulary "{key}" is absent from the list')
def vocabulary_absent(context, key):
    response = context.api.request("GET", "/vocabularies", user="ga-viewer", params={"name": name(context, key)})
    assert response.status_code == 200, response.text
    body = response_json(response)
    assert body.get("total") == 0 and body.get("items") == [], body


@then('vocabulary "{key}" has only versions "{versions}"')
def vocabulary_only_versions(context, key, versions):
    response = context.api.request("GET", "/vocabularies/" + name(context, key) + "/versions", user="ga-viewer", params={"pageSize": 100})
    assert response.status_code == 200, response.text
    actual = sorted(item["version"] for item in response_json(response).get("items", []))
    assert actual == sorted(int(item) for item in versions.split("|")), actual


@then('version "{version}" of vocabulary "{key}" has status "{status}"')
def version_has_status(context, version, key, status):
    response = context.api.request("GET", "/vocabularies/" + name(context, key) + "/versions/" + version, user="ga-viewer")
    assert response.status_code == 200, response.text
    assert response_json(response).get("status") == status, response_json(response)


@then('vocabulary "{key}" has status "{status}"')
def vocabulary_has_status(context, key, status):
    response = context.api.request("GET", "/vocabularies/" + name(context, key), user="ga-viewer")
    assert response.status_code == 200, response.text
    assert response_json(response).get("status") == status, response_json(response)


@then('the download is the content of version "{version}" of vocabulary "{key}"')
def download_version_content(context, version, key):
    assert context.response.content == context.uploads[(key, int(version))], "Downloaded bytes differ"


@then('the download is the content of external vocabulary "{key}"')
def download_external_content(context, key):
    assert context.response.content == context.external[key]["content"], "Downloaded bytes differ"


@then('the download filename is "{filename}"')
def download_filename(context, filename):
    expected = 'attachment; filename="' + render(context, filename) + '"'
    assert context.response.headers.get("Content-Disposition") == expected, context.response.headers


@then('the response took at most "{seconds}" seconds')
def response_within(context, seconds):
    assert context.elapsed <= float(seconds), context.elapsed


@when('I create a vocabulary with a name of length "{length}"')
def create_name_length(context, length):
    length = int(length)
    alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
    while True:
        number = uuid.uuid4().int
        candidate = "A"
        for _ in range(length - 1):
            candidate += alphabet[number % len(alphabet)]
            number //= len(alphabet)
        if length > 64:
            break
        response = context.api.request("GET", "/vocabularies", user="ga-viewer", params={"name": candidate})
        if response.status_code == 200 and response_json(response).get("total") == 0:
            break
    context.names["Boundary"] = candidate
    content = valid_content(context, "Boundary")
    perform(
        context,
        "POST",
        "/vocabularies",
        data={"name": candidate, "description": "Boundary name", "changelog": "Initial version."},
        files={"vocabularyFile": ("vocabulary.ttl", content, "text/turtle")},
    )
    if context.response.status_code == 201:
        context.uploads[("Boundary", 1)] = content


def create_metadata_values(context, key, description, changelog):
    content = valid_content(context, key)
    parts = [
        {"name": "name", "value": name(context, key)},
        {"name": "description", "value": description},
        {"name": "changelog", "value": changelog},
        {"name": "vocabularyFile", "value": content, "file": True},
    ]
    body, content_type = multipart_body(parts)
    headers = dict(context.headers)
    headers["Content-Type"] = content_type
    context.headers = headers
    perform(context, "POST", "/vocabularies", data=body)
    context.last_multipart["vocabularyFile"] = content
    if context.response.status_code == 201:
        context.uploads[(key, 1)] = content


@when('I create vocabulary "{key}" with a description of length "{length}" and a changelog of length "{changelog_length}"')
def create_metadata_lengths(context, key, length, changelog_length):
    create_metadata_values(context, key, "x" * int(length), "x" * int(changelog_length))


@when('I create vocabulary "{key}" with padded description length "{length}" and padded changelog length "{changelog_length}"')
def create_padded_metadata_lengths(context, key, length, changelog_length):
    create_metadata_values(context, key, " " + "x" * int(length) + " ", " " + "x" * int(changelog_length) + " ")


@when('I create vocabulary "{key}" with whitespace-only "{field}"')
def create_whitespace_metadata(context, key, field):
    description = " \t " if field == "description" else "Valid description"
    changelog = " \t " if field == "changelog" else "Valid changelog"
    create_metadata_values(context, key, description, changelog)


@then('the response field "{path}" is a UTC timestamp')
def response_utc_timestamp(context, path):
    import re
    value = field(response_json(context.response), path)
    assert re.fullmatch(r"\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z", value), (path, value)


@when('I resubmit the latest version of vocabulary "{key}" with description "{description}" and changelog "{changelog}"')
def resubmit_latest(context, key, description, changelog):
    version = len(context.created_versions.get(key, []))
    content = context.uploads[(key, version)]
    perform(
        context,
        "POST",
        "/vocabularies/" + name(context, key) + "/versions",
        data={"description": render(context, description), "changelog": render(context, changelog)},
        files={"vocabularyFile": ("vocabulary.ttl", content, "text/turtle")},
    )


@when('I create a new version of vocabulary "{key}" with only the description "{description}" changed')
def description_only_version(context, key, description):
    version = len(context.created_versions.get(key, []))
    content = context.uploads[(key, version)]
    perform(
        context,
        "POST",
        "/vocabularies/" + name(context, key) + "/versions",
        data={"description": render(context, description), "changelog": "Description changed."},
        files={"vocabularyFile": ("vocabulary.ttl", content, "text/turtle")},
    )
    if context.response.status_code == 201:
        body = response_json(context.response)
        context.uploads[(key, body["version"])] = content
        context.created_versions.setdefault(key, []).append(body)


@when('I create "{count}" changed versions of vocabulary "{key}" sequentially')
def sequential_changed_versions(context, count, key):
    for index in range(int(count)):
        context.response = create_version(context, key, "Churn " + str(index), "Churn change " + str(index))
        context.responses.append(context.response)


@then("the parallel Location headers are distinct")
def parallel_locations_distinct(context):
    locations = [response.headers.get("Location") for response in context.responses]
    assert all(locations), locations
    assert len(locations) == len(set(locations)), locations


@then('only one vocabulary "{key}" is stored')
def only_one_vocabulary(context, key):
    response = context.api.request("GET", "/vocabularies", user="ga-viewer", params={"name": name(context, key)})
    assert response.status_code == 200, response.text
    body = response_json(response)
    assert body.get("total") == 1 and len(body.get("items", [])) == 1, body


def current_vocabulary(context, key):
    response = context.api.request("GET", "/vocabularies/" + name(context, key), user="ga-viewer")
    assert response.status_code == 200, response.text
    return response_json(response)


def current_version(context, key, version):
    response = context.api.request("GET", "/vocabularies/" + name(context, key) + "/versions/" + str(version), user="ga-viewer")
    assert response.status_code == 200, response.text
    return response_json(response)


@given('I record timestamps for vocabulary "{key}" and versions "{versions}"')
def record_timestamps(context, key, versions):
    recorded = {"vocabulary": current_vocabulary(context, key)["lastUpdateDate"], "versions": {}}
    for version in versions.split("|") if versions != "-" else []:
        recorded["versions"][version] = current_version(context, key, version)["lastUpdateDate"]
    context.recorded_timestamps = recorded


@then('the recorded timestamps advanced for vocabulary "{key}" and versions "{versions}"')
def timestamps_advanced(context, key, versions):
    recorded = context.recorded_timestamps
    vocabulary_date = current_vocabulary(context, key)["lastUpdateDate"]
    assert vocabulary_date > recorded["vocabulary"], (recorded["vocabulary"], vocabulary_date)
    version_dates = []
    for version in versions.split("|") if versions != "-" else []:
        version_date = current_version(context, key, version)["lastUpdateDate"]
        assert version_date > recorded["versions"][version], (recorded["versions"][version], version_date)
        version_dates.append(version_date)
        recorded["versions"][version] = version_date
    if version_dates:
        change_time = response_json(context.response)["lastUpdateDate"]
        assert vocabulary_date == change_time, (vocabulary_date, change_time)
        assert all(value == change_time for value in version_dates), (version_dates, change_time)
    recorded["vocabulary"] = vocabulary_date


@then('the recorded vocabulary timestamp advanced for "{key}"')
def vocabulary_timestamp_advanced(context, key):
    timestamps_advanced(context, key, "-")


@then('the recorded timestamps are unchanged for vocabulary "{key}" and versions "{versions}"')
def timestamps_unchanged(context, key, versions):
    recorded = context.recorded_timestamps
    assert current_vocabulary(context, key)["lastUpdateDate"] == recorded["vocabulary"]
    for version in versions.split("|") if versions != "-" else []:
        assert current_version(context, key, version)["lastUpdateDate"] == recorded["versions"][version]


@then('the recorded timestamp is unchanged for version "{version}" of vocabulary "{key}"')
def version_timestamp_unchanged(context, version, key):
    assert current_version(context, key, version)["lastUpdateDate"] == context.recorded_timestamps["versions"][version]


@then('the last update date of version "{old_version}" equals the creation date of version "{new_version}" of vocabulary "{key}"')
def version_update_timestamp(context, old_version, new_version, key):
    old = context.api.request("GET", "/vocabularies/" + name(context, key) + "/versions/" + old_version, user="ga-viewer")
    new = context.api.request("GET", "/vocabularies/" + name(context, key) + "/versions/" + new_version, user="ga-viewer")
    assert old.status_code == 200 and new.status_code == 200
    assert response_json(old)["lastUpdateDate"] == response_json(new)["creationDate"], (response_json(old), response_json(new))


@then("the vocabulary last update date equals the version last update date")
def vocabulary_version_update_timestamp(context):
    version_body = response_json(context.response)
    response = context.api.request("GET", "/vocabularies/" + version_body["name"], user="ga-viewer")
    assert response.status_code == 200, response.text
    assert response_json(response)["lastUpdateDate"] == version_body["lastUpdateDate"], (response_json(response), version_body)


@then('the problem has an issue with in "{location}" and name "{issue_name}"')
def problem_named_issue(context, location, issue_name):
    context.issue = find_issue(response_json(context.response), render(context, location), render(context, issue_name))


@when('I send an internal search with "{count}" items')
def send_internal_search_count(context, count):
    count = int(count)
    perform(context, "POST", "/vocabularies/searches", json={"items": [{"name": name(context, "A")} for _ in range(count)]})


@given("the API is forced to return an internal server error")
def forced_internal_error(context):
    raise NotImplementedError("D179 assigns the 500 case to unit tests and forbids fault injection")


@when('I register external vocabulary "{key}" with "{count}" aliases')
def register_alias_count(context, key, count):
    count = int(count)
    parts = [
        {"name": "name", "value": name(context, key)},
        {"name": "namespaceUri", "value": "https://example.com/" + context.run_id + "/aliases/main"},
    ]
    aliases = ["https://example.com/" + context.run_id + "/aliases/" + str(index) for index in range(count)]
    parts.extend({"name": "aliasUris", "value": value} for value in aliases)
    context.external[key] = {"aliases": aliases}
    content = valid_content(context, key)
    parts.append({"name": "vocabularyFile", "value": content, "file": True})
    body, content_type = multipart_body(parts)
    headers = dict(context.headers)
    headers["Content-Type"] = content_type
    context.headers = headers
    perform(context, "POST", "/external-vocabularies", data=body)
    context.last_multipart["vocabularyFile"] = content


@when('I send an external search with "{namespace_count}" namespace URIs and "{alias_count}" alias URIs')
def send_external_search_counts(context, namespace_count, alias_count):
    body = {}
    namespace_count = int(namespace_count)
    alias_count = int(alias_count)
    if namespace_count:
        body["namespaceUris"] = ["https://example.com/" + context.run_id + "/search/n" + str(index) for index in range(namespace_count)]
    if alias_count:
        body["aliasUris"] = ["https://example.com/" + context.run_id + "/search/a" + str(index) for index in range(alias_count)]
    perform(context, "POST", "/external-vocabulary/searches", json=body)


@then('the response field "{path}" has "{count}" entries')
def response_array_length(context, path, count):
    actual = field(response_json(context.response), path)
    assert isinstance(actual, list) and len(actual) == int(count), (path, actual)


@then('the external aliases for "{key}" are returned in request order')
def external_alias_order(context, key):
    actual = response_json(context.response).get("aliasUris")
    assert actual == context.external[key]["aliases"], (actual, context.external[key]["aliases"])


@then("the download is the last uploaded vocabulary content")
def download_last_upload(context):
    assert context.response.content == context.last_multipart["vocabularyFile"], "Downloaded bytes differ"


@when('I send operation "{method}" to "{path}" with optional JSON "{json_text}" as "{user}"')
def send_operation(context, method, path, json_text, user):
    if json_text == "-":
        perform(context, method, path, user)
    else:
        perform(context, method, path, user, json=json_argument(context, json_text))


@then('the response header "{header}" is absent')
def response_header_absent(context, header):
    assert header not in context.response.headers, context.response.headers


@given('vocabulary "{key}" has "{count}" versions')
def given_many_versions(context, key, count):
    create_vocabulary(context, key, "Version 1", "Initial version.")
    for index in range(2, int(count) + 1):
        create_version(context, key, "Version " + str(index), "Change " + str(index))


@given('"{count}" vocabularies with prefix "{prefix}"')
def given_many_vocabularies(context, count, prefix):
    for index in range(int(count)):
        create_vocabulary(context, prefix + str(index), "Version 1", "Initial version.")


def register_external_description_value(context, key, description):
    content = valid_content(context, key)
    parts = [
        {"name": "name", "value": name(context, key)},
        {"name": "namespaceUri", "value": "https://example.com/" + context.run_id + "/description"},
        {"name": "description", "value": description},
        {"name": "vocabularyFile", "value": content, "file": True},
    ]
    body, content_type = multipart_body(parts)
    headers = dict(context.headers)
    headers["Content-Type"] = content_type
    context.headers = headers
    perform(context, "POST", "/external-vocabularies", data=body)
    context.last_multipart["vocabularyFile"] = content


@when('I register external vocabulary "{key}" with a description of length "{length}"')
def register_external_description_length(context, key, length):
    register_external_description_value(context, key, "x" * int(length))


@when('I register external vocabulary "{key}" with a whitespace-only description')
def register_external_whitespace_description(context, key):
    register_external_description_value(context, key, " \t ")


@when('I register external vocabulary "{key}" with a padded description of length "{length}"')
def register_external_padded_description(context, key, length):
    register_external_description_value(context, key, " " + "x" * int(length) + " ")


@when('I send a multipart request of exactly "{size}" bytes to "{path}" as "{user}"')
def send_exact_multipart_size(context, size, path, user):
    size = int(size)
    parts = [
        {"name": "vocabularyFile", "value": turtle_bytes(context, "Exact", 5 * 1024 * 1024), "file": True},
        {"name": "padding", "value": b""},
    ]
    base_body, content_type = multipart_body(parts)
    parts[1]["value"] = b"x" * (size - len(base_body))
    body, content_type = multipart_body(parts)
    assert len(body) == size, (len(body), size)
    headers = dict(context.headers)
    headers["Content-Type"] = content_type
    context.headers = headers
    perform(context, "POST", path, user, data=body)


@given('a token whose email claim is absent and preferred_username is "{username}"')
def token_without_email(context, username):
    raise NotImplementedError("The build profile has no test user without an email claim")


@given("a store that delays every read by more than 10 seconds")
def slow_store(context):
    raise NotImplementedError("Requires STORE_SLOW_API_URL and a controllable delayed store with a call journal")


@then('the response field "{path}" has "{count}" characters')
def response_string_length(context, path, count):
    actual = field(response_json(context.response), path)
    assert isinstance(actual, str) and len(actual) == int(count), (path, actual)


@when('I send "{method}" to "{path}" as "{user}"')
def send_simple(context, method, path, user):
    if method.upper() == "HEAD":
        send_raw_method(context, method, path, user)
    else:
        perform(context, method, path, user)


@when('I send "{method}" to "{path}"')
def send_simple_default_user(context, method, path):
    perform(context, method, path)
