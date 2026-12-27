import base64
import datetime as dt
import json
import os
import random
import re
import string
import threading
import time
import urllib.parse
import uuid

import requests
from behave import step, use_step_matcher

FIXTURES_DIR = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "fixtures"))
use_step_matcher("re")

TOKEN_CACHE = {}


def env(name, default=None):
    value = os.environ.get(name)
    return default if value is None or value == "" else value


def admin_user():
    return env("USER_ADMIN", "ga-admin")


def viewer_user():
    return env("USER_VIEWER", "ga-viewer")


def norole_user():
    return env("USER_NOROLE", "ga-norole")


def user_password():
    return env("PASSWORD", "Password1!")


def admin_email():
    return env("ADMIN_EMAIL", "ga-admin@example.com")


def token_url():
    return env("TOKEN_URL", "http://localhost:8193/realms/simpl/protocol/openid-connect/token")


def other_token_url():
    return env("TOKEN_URL_OTHER", "http://localhost:8193/realms/simpl-other/protocol/openid-connect/token")


def decode_jwt_exp(token):
    try:
        payload = token.split(".")[1]
        payload += "=" * (-len(payload) % 4)
        data = json.loads(base64.urlsafe_b64decode(payload.encode("ascii")))
        exp = data.get("exp")
        return int(exp) if exp is not None else None
    except Exception:
        return None


def fetch_token(url, client, username, cache=True):
    if cache:
        key = (url, client, username)
        cached = TOKEN_CACHE.get(key)
        if cached:
            token, exp = cached
            if exp is None or exp > time.time() + 30:
                return token
    data = {
        "grant_type": "password",
        "client_id": client,
        "username": username,
        "password": user_password(),
        "scope": "openid",
    }
    resp = requests.post(url, data=data, timeout=20)
    if resp.status_code != 200:
        raise AssertionError(
            "Token request failed for client %s user %s: %s %s" % (client, username, resp.status_code, resp.text)
        )
    token = resp.json()["access_token"]
    if cache:
        TOKEN_CACHE[(url, client, username)] = (token, decode_jwt_exp(token))
    return token


def token_for_mode(mode):
    if mode == "admin":
        return fetch_token(token_url(), env("TOKEN_CLIENT", "vocabulary-tests"), admin_user())
    if mode == "viewer":
        return fetch_token(token_url(), env("TOKEN_CLIENT", "vocabulary-tests"), viewer_user())
    if mode == "norole":
        return fetch_token(token_url(), env("TOKEN_CLIENT", "vocabulary-tests"), norole_user())
    if mode == "noaud":
        return fetch_token(token_url(), env("TOKEN_CLIENT_NOAUD", "vocabulary-tests-noaud"), admin_user())
    if mode == "otherissuer":
        return fetch_token(
            other_token_url(),
            env("TOKEN_CLIENT_OTHER", env("TOKEN_CLIENT", "vocabulary-tests")),
            admin_user(),
        )
    if mode == "short":
        return fetch_token(
            token_url(), env("TOKEN_CLIENT_SHORT", "vocabulary-tests-short"), admin_user(), cache=False
        )
    raise AssertionError("Unknown auth mode: %s" % mode)


def current_token(context):
    mode = context.auth_mode
    if mode in ("none", "raw_none"):
        return None
    if mode == "raw":
        return context.raw_token
    return token_for_mode(mode)


def auth_token(context, auth):
    if auth == "current":
        return current_token(context)
    if auth in (None, False):
        return None
    if auth in ("admin", "viewer", "norole", "noaud", "otherissuer", "short"):
        return token_for_mode(auth)
    return auth


def map_name(context, logical):
    if logical in context.names:
        return context.names[logical]
    clean = "".join(ch for ch in logical if ch.isalnum())
    if not clean:
        clean = "X"
    actual = context.run_prefix + clean
    if len(actual) > 64:
        actual = actual[:64]
    context.names[logical] = actual
    return actual


def resolve_text(context, text):
    if not isinstance(text, str):
        return text
    out = text
    out = out.replace("{run}", context.run_prefix)
    out = out.replace("{contentBase}", context.content_base)
    out = out.replace("{adminEmail}", admin_email())
    out = re.sub(r"\{name:([^}]+)\}", lambda m: map_name(context, m.group(1)), out)
    out = re.sub(r"@mapped:([A-Za-z0-9_]+)", lambda m: map_name(context, m.group(1)), out)
    return out


def load_fixture(name):
    path = os.path.join(FIXTURES_DIR, name)
    with open(path, "rb") as handle:
        return handle.read()


def valid_turtle_bytes():
    return load_fixture("valid.ttl")


def unique_turtle_bytes(tag):
    base = valid_turtle_bytes()
    return base + ("\n# %s %s\n" % (tag, uuid.uuid4().hex)).encode("utf-8")


def generated_name(context, length):
    base = ("N" + context.run_id + uuid.uuid4().hex + ("A" * 100)).upper()
    return base[:length]


def large_turtle_bytes(size):
    base = (
        b'@prefix skos: <http://www.w3.org/2004/02/skos/core#> .\n'
        b'@prefix ex: <https://example.org/large#> .\n'
        b'ex:Concept a skos:Concept ;\n'
        b'    skos:prefLabel "Large"@en .\n'
    )
    if size <= len(base):
        return base[:size]
    pad = size - len(base) - 2
    return b"#" + (b"x" * pad) + b"\n" + base


def request(
    context,
    method,
    path,
    auth="current",
    json_body=None,
    data=None,
    files=None,
    headers=None,
    content=None,
    timeout=90,
):
    path = resolve_text(context, path)
    url = context.base_url.rstrip("/") + (path if path.startswith("/") else "/" + path)
    all_headers = dict(headers or {})
    token = auth_token(context, auth)
    if token:
        all_headers.setdefault("Authorization", "Bearer " + token)
    if json_body is not None:
        all_headers.setdefault("Content-Type", "application/json")
        content = json.dumps(json_body).encode("utf-8")
    body = content if content is not None else data
    started = time.monotonic()
    resp = requests.request(method, url, headers=all_headers, data=body, files=files, timeout=timeout)
    context.last_elapsed = time.monotonic() - started
    context.resp = resp
    return resp


def json_body_of(resp):
    try:
        return resp.json()
    except Exception:
        return None


def record_upload(context, path, files):
    resp = context.resp
    if resp is None or resp.status_code != 201:
        return
    body = json_body_of(resp) or {}
    uploaded = None
    for item in files or []:
        if item[0] == "vocabularyFile":
            value = item[1]
            if isinstance(value, tuple):
                raw = value[1]
                uploaded = raw.encode("utf-8") if isinstance(raw, str) else raw
            elif isinstance(value, bytes):
                uploaded = value
            elif isinstance(value, str):
                uploaded = value.encode("utf-8")
    name = body.get("name")
    if not name:
        return
    if path == "/external-vocabularies":
        if uploaded is not None:
            context.ext_files[name] = uploaded
        return
    if path.startswith("/vocabularies"):
        version = body.get("version")
        if version is not None:
            version = int(version)
            if uploaded is not None:
                context.files[(name, version)] = uploaded
                context.files_latest[name] = uploaded
            context.data.setdefault(name, {})["body"] = body
            if uploaded is not None:
                context.data[name].setdefault("files", {})[version] = uploaded


def build_parts(context, table):
    files = []
    for row in table:
        field = resolve_text(context, row.get("field", ""))
        raw_value = row.get("value", "")
        filename = row.get("filename", "") or ""
        if field == "@blank":
            field = ""
        is_file = field == "vocabularyFile" or bool(filename)
        if raw_value.startswith("@fixture:"):
            value = load_fixture(raw_value.split(":", 1)[1])
            is_file = True
        elif raw_value.startswith("@large:"):
            value = large_turtle_bytes(int(raw_value.split(":", 1)[1]))
            is_file = True
        elif raw_value == "@empty":
            value = b"" if is_file else ""
        elif raw_value == "@blank":
            value = ""
        elif raw_value.startswith("@name:"):
            value = generated_name(context, int(raw_value.split(":", 1)[1]))
        elif raw_value.startswith("@text:"):
            value = "x" * int(raw_value.split(":", 1)[1])
        else:
            value = resolve_text(context, raw_value)
        if is_file:
            if isinstance(value, str):
                value = value.encode("utf-8")
            files.append((field, (filename or "vocab.ttl", value, "text/turtle")))
        else:
            files.append((field, (None, value)))
    return files


def perform_multipart(context, path, parts, auth="current"):
    resolved_path = resolve_text(context, path)
    files = build_parts(context, parts) if hasattr(parts, "__iter__") and not isinstance(parts, list) else parts
    resp = request(context, "POST", resolved_path, auth=auth, files=files)
    record_upload(context, resolved_path, files)
    return resp


def create_vocabulary_setup(context, logical, description=None, changelog="Initial version.", file_bytes=None):
    name = map_name(context, logical)
    if description is None:
        description = "Description for " + logical
    if file_bytes is None:
        file_bytes = valid_turtle_bytes()
    files = [
        ("name", (None, name)),
        ("description", (None, description)),
        ("changelog", (None, changelog)),
        ("vocabularyFile", ("vocab.ttl", file_bytes, "text/turtle")),
    ]
    resp = request(context, "POST", "/vocabularies", auth="admin", files=files)
    if resp.status_code != 201:
        raise AssertionError("Setup create failed: %s %s" % (resp.status_code, resp.text))
    record_upload(context, "/vocabularies", files)
    return resp


def create_version_setup(context, logical, description=None, changelog="Change.", file_bytes=None):
    name = map_name(context, logical)
    if description is None:
        description = "Description for %s version %s" % (logical, uuid.uuid4().hex[:6])
    if file_bytes is None:
        file_bytes = unique_turtle_bytes("setup")
    files = [
        ("description", (None, description)),
        ("changelog", (None, changelog)),
        ("vocabularyFile", ("vocab.ttl", file_bytes, "text/turtle")),
    ]
    resp = request(context, "POST", "/vocabularies/%s/versions" % name, auth="admin", files=files)
    if resp.status_code != 201:
        raise AssertionError("Setup new version failed: %s %s" % (resp.status_code, resp.text))
    record_upload(context, "/vocabularies/%s/versions" % name, files)
    return resp


def register_external_setup(context, logical, namespace_uri, aliases=None, description=None, source_uri=None, file_bytes=None):
    name = map_name(context, logical)
    if aliases is None:
        aliases = []
    if file_bytes is None:
        file_bytes = valid_turtle_bytes()
    fields = [
        ("name", (None, name)),
        ("namespaceUri", (None, resolve_text(context, namespace_uri))),
    ]
    for alias in aliases:
        if alias:
            fields.append(("aliasUris", (None, resolve_text(context, alias))))
    if description is not None:
        fields.append(("description", (None, resolve_text(context, description))))
    if source_uri is not None:
        fields.append(("sourceUri", (None, resolve_text(context, source_uri))))
    fields.append(("vocabularyFile", ("ext.ttl", file_bytes, "text/turtle")))
    resp = request(context, "POST", "/external-vocabularies", auth="admin", files=fields)
    if resp.status_code != 201:
        raise AssertionError("Setup external register failed: %s %s" % (resp.status_code, resp.text))
    record_upload(context, "/external-vocabularies", fields)
    return resp


def parse_aliases(context, aliases):
    if aliases is None:
        return []
    aliases = aliases.strip()
    if aliases in ("", "none", "[]"):
        return []
    return [part.strip() for part in aliases.split(",") if part.strip()]


def assert_problem(context, status, ptype):
    status = int(status)
    resp = context.resp
    assert resp.status_code == status, "Expected status %s, got %s: %s" % (status, resp.status_code, resp.text)
    ctype = resp.headers.get("Content-Type", "")
    assert ctype.split(";")[0].strip().lower() == "application/problem+json", (
        "Expected application/problem+json, got %s" % ctype
    )
    body = resp.json()
    assert body.get("type") == ptype, "Expected problem type %s, got %s" % (ptype, body.get("type"))
    assert body.get("status") == status, "Expected problem body status %s, got %s" % (status, body.get("status"))
    context.problem = body
    return body


def get_json_path(body, path):
    current = body
    for part in path.split("."):
        if isinstance(current, list):
            try:
                index = int(part)
            except ValueError:
                return False, None
            if index < 0 or index >= len(current):
                return False, None
            current = current[index]
        elif isinstance(current, dict):
            if part not in current:
                return False, None
            current = current[part]
        else:
            return False, None
    return True, current


def compare_expected(actual, expected):
    if isinstance(actual, bool):
        return str(actual).lower() == str(expected).lower()
    if isinstance(actual, int) and not isinstance(actual, bool):
        try:
            return actual == int(expected)
        except ValueError:
            return False
    if actual is None:
        return str(expected).lower() in ("null", "none")
    return str(actual) == str(expected)


# ---------------------------------------------------------------------------
# Environment / authentication


@step(r'I am authenticated as the administrator')
def step_auth_admin(context):
    context.auth_mode = "admin"


@step(r'I am authenticated as a viewer')
def step_auth_viewer(context):
    context.auth_mode = "viewer"


@step(r'I am authenticated as a user without a role')
def step_auth_norole(context):
    context.auth_mode = "norole"


@step(r'I am not authenticated')
def step_auth_none(context):
    context.auth_mode = "none"


@step(r'I hold a token from the client without the audience')
def step_token_noaud(context):
    context.raw_token = token_for_mode("noaud")
    context.auth_mode = "raw"


@step(r'I hold a token from the other realm')
def step_token_other(context):
    context.raw_token = token_for_mode("otherissuer")
    context.auth_mode = "raw"


@step(r'I hold an expired short-lived token')
def step_token_expired(context):
    token = token_for_mode("short")
    exp = decode_jwt_exp(token)
    if exp is None:
        time.sleep(float(env("SHORT_TOKEN_WAIT_SECONDS", "11")))
    else:
        wait = exp - time.time() + 1.5
        if wait > 0:
            time.sleep(wait)
    context.raw_token = token
    context.auth_mode = "raw"


@step(r'(?P<milliseconds>\d+) milliseconds pass')
def step_sleep_ms(context, milliseconds):
    time.sleep(int(milliseconds) / 1000.0)


@step(r'I note the current UTC time as the reference time')
def step_note_time(context):
    context.reference_time = time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime())


# ---------------------------------------------------------------------------
# Setup data steps


@step(r'a vocabulary named "(?P<logical>[^"]+)" exists')
def given_vocab_exists(context, logical):
    create_vocabulary_setup(context, logical)


@step(r'a vocabulary named "(?P<logical>[^"]+)" exists with description "(?P<description>[^"]+)" and changelog "(?P<changelog>[^"]+)"')
def given_vocab_exists_desc(context, logical, description, changelog):
    create_vocabulary_setup(context, logical, resolve_text(context, description), resolve_text(context, changelog))


@step(r'a vocabulary named "(?P<logical>[^"]+)" exists with this Turtle file')
def given_vocab_exists_turtle(context, logical):
    create_vocabulary_setup(context, logical, file_bytes=resolve_text(context, context.text).encode("utf-8"))


@step(r'a vocabulary named "(?P<logical>[^"]+)" exists with description "(?P<description>[^"]+)" and this Turtle file')
def given_vocab_exists_desc_turtle(context, logical, description):
    create_vocabulary_setup(
        context, logical, resolve_text(context, description), file_bytes=resolve_text(context, context.text).encode("utf-8")
    )


@step(r'a vocabulary named "(?P<logical>[^"]+)" exists with (?P<count>\d+) versions')
def given_vocab_with_versions(context, logical, count):
    count = int(count)
    create_vocabulary_setup(context, logical)
    for index in range(2, count + 1):
        create_version_setup(
            context,
            logical,
            description="Description for %s version %s" % (logical, index),
            changelog="Change for version %s" % index,
            file_bytes=unique_turtle_bytes("v%s" % index),
        )


@step(r'vocabulary "(?P<logical>[^"]+)" has status "(?P<status>[^"]+)"')
def given_vocab_status(context, logical, status):
    name = map_name(context, logical)
    resp = request(context, "PATCH", "/vocabularies/%s" % name, auth="admin", json_body={"status": status})
    if resp.status_code != 200:
        raise AssertionError("Setup vocabulary status failed: %s %s" % (resp.status_code, resp.text))


@step(r'version (?P<version>\d+) of vocabulary "(?P<logical>[^"]+)" has status "(?P<status>[^"]+)"')
def given_version_status(context, version, logical, status):
    name = map_name(context, logical)
    resp = request(
        context, "PATCH", "/vocabularies/%s/versions/%s" % (name, version), auth="admin", json_body={"status": status}
    )
    if resp.status_code != 200:
        raise AssertionError("Setup version status failed: %s %s" % (resp.status_code, resp.text))


@step(r'an external vocabulary named "(?P<logical>[^"]+)" exists with namespaceUri "(?P<namespace>[^"]+)"')
def given_external_exists(context, logical, namespace):
    register_external_setup(context, logical, namespace)


@step(r'an external vocabulary named "(?P<logical>[^"]+)" exists with namespaceUri "(?P<namespace>[^"]+)" and aliasUris "(?P<aliases>[^"]*)"')
def given_external_exists_aliases(context, logical, namespace, aliases):
    register_external_setup(context, logical, namespace, parse_aliases(context, aliases))


# ---------------------------------------------------------------------------
# High level when steps


@step(r'I request the vocabulary list')
def when_list(context):
    request(context, "GET", "/vocabularies")


@step(r'I request the vocabulary list with query "(?P<query>[^"]+)"')
def when_list_query(context, query):
    query = resolve_text(context, query)
    path = "/vocabularies" + ("?" + query if query else "")
    request(context, "GET", path)


@step(r'I request the vocabulary list for this scenario')
def when_list_scenario(context):
    request(context, "GET", "/vocabularies?name=%s" % context.run_prefix)


@step(r'I request the vocabulary list for this scenario with query "(?P<query>[^"]+)"')
def when_list_scenario_query(context, query):
    query = resolve_text(context, query)
    request(context, "GET", "/vocabularies?name=%s&%s" % (context.run_prefix, query))


@step(r'I request the vocabulary list with name filter "(?P<value>[^"]+)"')
def when_list_name_filter(context, value):
    value = resolve_text(context, value)
    encoded = urllib.parse.quote(value, safe="")
    request(context, "GET", "/vocabularies?name=%s" % encoded)


@step(r'I request the vocabulary "(?P<logical>[^"]+)"')
def when_get_vocabulary(context, logical):
    request(context, "GET", "/vocabularies/%s" % map_name(context, logical))


@step(r'I request the version history of "(?P<logical>[^"]+)"')
def when_get_versions(context, logical):
    request(context, "GET", "/vocabularies/%s/versions" % map_name(context, logical))


@step(r'I request the version history of "(?P<logical>[^"]+)" with query "(?P<query>[^"]+)"')
def when_get_versions_query(context, logical, query):
    query = resolve_text(context, query)
    request(context, "GET", "/vocabularies/%s/versions%s" % (map_name(context, logical), "?" + query if query else ""))


@step(r'I request version "(?P<version>[^"]+)" of vocabulary "(?P<logical>[^"]+)"')
def when_get_version(context, version, logical):
    request(context, "GET", "/vocabularies/%s/versions/%s" % (map_name(context, logical), resolve_text(context, version)))


@step(r'I request the content of vocabulary "(?P<logical>[^"]+)"')
def when_get_content(context, logical):
    request(context, "GET", "/content/%s" % map_name(context, logical))


@step(r'I request version "(?P<version>[^"]+)" content of vocabulary "(?P<logical>[^"]+)"')
def when_get_version_content(context, version, logical):
    request(context, "GET", "/content/%s/versions/%s" % (map_name(context, logical), resolve_text(context, version)))


@step(r'I patch the status of vocabulary "(?P<logical>[^"]+)" to "(?P<status>[^"]+)"')
def when_patch_vocab_status(context, logical, status):
    request(
        context, "PATCH", "/vocabularies/%s" % map_name(context, logical), json_body={"status": resolve_text(context, status)}
    )


@step(r'I patch the status of version "(?P<version>[^"]+)" of vocabulary "(?P<logical>[^"]+)" to "(?P<status>[^"]+)"')
def when_patch_version_status(context, version, logical, status):
    request(
        context,
        "PATCH",
        "/vocabularies/%s/versions/%s" % (map_name(context, logical), resolve_text(context, version)),
        json_body={"status": resolve_text(context, status)},
    )


@step(r'I create vocabulary "(?P<logical>[^"]+)" with description "(?P<description>[^"]+)" and changelog "(?P<changelog>[^"]+)" and this Turtle file')
def when_create_vocab_doc(context, logical, description, changelog):
    name = map_name(context, logical)
    file_bytes = resolve_text(context, context.text).encode("utf-8")
    files = [
        ("name", (None, name)),
        ("description", (None, resolve_text(context, description))),
        ("changelog", (None, resolve_text(context, changelog))),
        ("vocabularyFile", ("vocab.ttl", file_bytes, "text/turtle")),
    ]
    resp = request(context, "POST", "/vocabularies", files=files)
    record_upload(context, "/vocabularies", files)
    return resp


@step(r'I create vocabulary "(?P<logical>[^"]+)" with this Turtle file')
def when_create_vocab_doc_default(context, logical):
    when_create_vocab_doc(context, logical, "Description for " + logical, "Initial version.")


@step(r'I create a new version of "(?P<logical>[^"]+)" with description "(?P<description>[^"]+)" and changelog "(?P<changelog>[^"]+)" and this Turtle file')
def when_create_version_doc(context, logical, description, changelog):
    name = map_name(context, logical)
    file_bytes = resolve_text(context, context.text).encode("utf-8")
    files = [
        ("description", (None, resolve_text(context, description))),
        ("changelog", (None, resolve_text(context, changelog))),
        ("vocabularyFile", ("vocab.ttl", file_bytes, "text/turtle")),
    ]
    path = "/vocabularies/%s/versions" % name
    resp = request(context, "POST", path, files=files)
    record_upload(context, path, files)
    return resp


@step(r'I create a new version of "(?P<logical>[^"]+)" with description "(?P<description>[^"]+)" and changelog "(?P<changelog>[^"]+)"')
def when_create_version_generated(context, logical, description, changelog):
    name = map_name(context, logical)
    file_bytes = unique_turtle_bytes("newversion")
    files = [
        ("description", (None, resolve_text(context, description))),
        ("changelog", (None, resolve_text(context, changelog))),
        ("vocabularyFile", ("vocab.ttl", file_bytes, "text/turtle")),
    ]
    path = "/vocabularies/%s/versions" % name
    resp = request(context, "POST", path, files=files)
    record_upload(context, path, files)
    return resp


@step(r'I create a new version of "(?P<logical>[^"]+)" with the same content and description "(?P<description>[^"]+)" and changelog "(?P<changelog>[^"]+)"')
def when_create_version_same(context, logical, description, changelog):
    name = map_name(context, logical)
    file_bytes = context.files_latest.get(name)
    if file_bytes is None:
        raise AssertionError("No stored content for %s" % name)
    files = [
        ("description", (None, resolve_text(context, description))),
        ("changelog", (None, resolve_text(context, changelog))),
        ("vocabularyFile", ("vocab.ttl", file_bytes, "text/turtle")),
    ]
    path = "/vocabularies/%s/versions" % name
    resp = request(context, "POST", path, files=files)
    record_upload(context, path, files)
    return resp


@step(r'I send a multipart POST to "(?P<path>[^"]+)" with parts')
def when_multipart_table(context, path):
    perform_multipart(context, path, context.table)


@step(r'I send a multipart POST to "(?P<path>[^"]+)" with a valid file and (?P<extra>\d+) extra unknown parts')
def when_multipart_extra(context, path, extra):
    extra = int(extra)
    name = map_name(context, "ManyParts")
    fields = [
        ("name", (None, name)),
        ("description", (None, "Many parts description")),
        ("changelog", (None, "Initial version.")),
        ("vocabularyFile", ("vocab.ttl", valid_turtle_bytes(), "text/turtle")),
    ]
    for index in range(extra):
        fields.append(("unknownField%s" % index, (None, "value")))
    resp = request(context, "POST", path, files=fields)
    record_upload(context, resolve_text(context, path), fields)
    return resp


@step(r'I register external vocabulary "(?P<logical>[^"]+)" with namespaceUri "(?P<namespace>[^"]+)" and aliasUris "(?P<aliases>[^"]+)" and this Turtle file')
def when_register_external_doc(context, logical, namespace, aliases):
    name = map_name(context, logical)
    file_bytes = resolve_text(context, context.text).encode("utf-8")
    fields = [
        ("name", (None, name)),
        ("namespaceUri", (None, resolve_text(context, namespace))),
    ]
    for alias in parse_aliases(context, aliases):
        fields.append(("aliasUris", (None, resolve_text(context, alias))))
    fields.append(("vocabularyFile", ("ext.ttl", file_bytes, "text/turtle")))
    resp = request(context, "POST", "/external-vocabularies", files=fields)
    record_upload(context, "/external-vocabularies", fields)
    return resp


@step(r'I register external vocabulary "(?P<logical>[^"]+)" with namespaceUri "(?P<namespace>[^"]+)" and this Turtle file')
def when_register_external_doc_noalias(context, logical, namespace):
    when_register_external_doc(context, logical, namespace, "")


@step(r'I search internal vocabularies with JSON')
def when_search_internal(context):
    payload = resolve_text(context, context.text)
    request(context, "POST", "/vocabularies/searches", json_body=json.loads(payload))


@step(r'I search external vocabularies with JSON')
def when_search_external(context):
    payload = resolve_text(context, context.text)
    request(context, "POST", "/external-vocabulary/searches", json_body=json.loads(payload))


@step(r'I download external content for namespaceUri "(?P<namespace>[^"]+)"')
def when_external_content(context, namespace):
    request(
        context,
        "POST",
        "/external-vocabularies/content",
        json_body={"namespaceUri": resolve_text(context, namespace)},
    )


@step(r'I delete external vocabulary "(?P<logical>[^"]+)"')
def when_delete_external(context, logical):
    request(context, "DELETE", "/external-vocabularies/%s" % map_name(context, logical))


# ---------------------------------------------------------------------------
# Generic HTTP steps


@step(r'I send a GET request to "(?P<path>[^"]+)"')
def when_generic_get(context, path):
    request(context, "GET", path)


@step(r'I send a GET request to "(?P<path>[^"]+)" without authentication')
def when_generic_get_noauth(context, path):
    request(context, "GET", path, auth=False)


@step(r'I send a GET request to "(?P<path>[^"]+)" with header "(?P<header>[^"]+)"')
def when_generic_get_header(context, path, header):
    key, _, value = header.partition(":")
    request(context, "GET", path, headers={key.strip(): resolve_text(context, value.strip())})


@step(r'I send a GET request to "(?P<path>[^"]+)" with Accept "(?P<accept>[^"]+)"')
def when_generic_get_accept(context, path, accept):
    request(context, "GET", path, headers={"Accept": resolve_text(context, accept)})


@step(r'I send a GET request to "(?P<path>[^"]+)" with tracing headers')
def when_generic_get_tracing(context, path):
    request(
        context,
        "GET",
        path,
        headers={
            "traceparent": "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01",
            "tracestate": "rojo=00f067aa0ba902b7",
        },
    )


@step(r'I send a GET request to a path of (?P<length>\d+) characters')
def when_generic_long_url(context, length):
    length = int(length)
    path = "/" + ("a" * length)
    request(context, "GET", path, auth="admin")


@step(r'I send a GET request to "(?P<path>[^"]+)" with a header of (?P<length>\d+) characters')
def when_generic_long_header(context, path, length):
    length = int(length)
    request(context, "GET", path, headers={"X-Long": "a" * length}, auth="admin")


@step(r'I send a POST request to "(?P<path>[^"]+)"')
def when_generic_post(context, path):
    request(context, "POST", path)


@step(r'I send a POST request to "(?P<path>[^"]+)" without authentication')
def when_generic_post_noauth(context, path):
    request(context, "POST", path, auth=False)


@step(r'I send a POST request to "(?P<path>[^"]+)" with JSON')
def when_generic_post_json(context, path):
    payload = resolve_text(context, context.text)
    request(context, "POST", path, json_body=json.loads(payload))


@step(r'I send a POST request to "(?P<path>[^"]+)" with JSON body "(?P<body>[^"]+)"')
def when_generic_post_json_inline(context, path, body):
    payload = resolve_text(context, body)
    request(context, "POST", path, json_body=json.loads(payload))


@step(r'I send a POST request to "(?P<path>[^"]+)" with content type "(?P<content_type>[^"]+)" and body')
def when_generic_post_raw(context, path, content_type):
    request(context, "POST", path, headers={"Content-Type": content_type}, content=resolve_text(context, context.text).encode("utf-8"))


@step(r'I send a PATCH request to "(?P<path>[^"]+)" with JSON')
def when_generic_patch_json(context, path):
    payload = resolve_text(context, context.text)
    request(context, "PATCH", path, json_body=json.loads(payload))


@step(r'I send a PATCH request to "(?P<path>[^"]+)" without authentication')
def when_generic_patch_noauth(context, path):
    request(context, "PATCH", path, auth=False)


@step(r'I send a DELETE request to "(?P<path>[^"]+)" without authentication')
def when_generic_delete_noauth(context, path):
    request(context, "DELETE", path, auth=False)


@step(r'I send a DELETE request to "(?P<path>[^"]+)"')
def when_generic_delete(context, path):
    request(context, "DELETE", path)


@step(r'I send an? (?P<method>PUT|QUERY|HEAD|OPTIONS|TRACE) request to "(?P<path>[^"]+)"')
def when_generic_other_method(context, method, path):
    request(context, method, path)


@step(r'I send an? (?P<method>PUT|QUERY|HEAD|OPTIONS|TRACE) request to "(?P<path>[^"]+)" without authentication')
def when_generic_other_method_noauth(context, method, path):
    request(context, method, path, auth=False)


@step(r'I send a request to "(?P<path>[^"]+)" with method "(?P<method>[^"]+)"')
def when_generic_method_inline(context, path, method):
    request(context, method, path)


@step(r'I send a request to "(?P<path>[^"]+)" with method "(?P<method>[^"]+)" without authentication')
def when_generic_method_inline_noauth(context, path, method):
    request(context, method, path, auth=False)


# ---------------------------------------------------------------------------
# Response status and problem assertions


@step(r'the response status is (?P<status>\d+)')
def then_status(context, status):
    status = int(status)
    assert context.resp is not None, "No response captured"
    assert context.resp.status_code == status, "Expected %s, got %s: %s" % (status, context.resp.status_code, context.resp.text)


@step(r'the response is a problem with status (?P<status>\d+) and type "(?P<problem_type>[^"]+)"')
def then_problem(context, status, problem_type):
    assert_problem(context, status, resolve_text(context, problem_type))


@step(r'the response is a problem with status (?P<status>\d+)')
def then_problem_without_type(context, status):
    status = int(status)
    resp = context.resp
    assert resp.status_code == int(status), "Expected status %s, got %s: %s" % (status, resp.status_code, resp.text)
    ctype = resp.headers.get("Content-Type", "")
    assert ctype.split(";")[0].strip().lower() == "application/problem+json", (
        "Expected application/problem+json, got %s" % ctype
    )
    body = resp.json()
    assert body.get("status") == int(status), "Expected problem body status %s, got %s" % (status, body.get("status"))
    context.problem = body


@step(r'the problem title is "(?P<title>[^"]+)"')
def then_problem_title(context, title):
    assert context.problem.get("title") == resolve_text(context, title), "Title was %r" % context.problem.get("title")


@step(r'the problem detail is "(?P<detail>[^"]+)"')
def then_problem_detail(context, detail):
    expected = resolve_text(context, detail)
    assert context.problem.get("detail") == expected, "Detail was %r, expected %r" % (context.problem.get("detail"), expected)


@step(r'the problem detail contains "(?P<text>[^"]+)"')
def then_problem_detail_contains(context, text):
    expected = resolve_text(context, text)
    assert expected in str(context.problem.get("detail", "")), "Detail was %r" % context.problem.get("detail")


@step(r'the response has no issues')
def then_no_issues(context):
    body = context.problem if context.problem is not None else json_body_of(context.resp)
    issues = body.get("issues") if body else None
    assert not issues, "Expected no issues, got %r" % issues


@step(r'the response has exactly (?P<count>\d+) issues')
def then_issue_count(context, count):
    count = int(count)
    body = context.problem if context.problem is not None else json_body_of(context.resp)
    issues = body.get("issues") or []
    assert len(issues) == count, "Expected %s issues, got %s: %r" % (count, len(issues), issues)


@step(r'the response has an issue in "(?P<where>[^"]+)" named "(?P<name>[^"]+)"')
def then_issue_in_name(context, where, name):
    body = context.problem if context.problem is not None else json_body_of(context.resp)
    expected_name = resolve_text(context, name)
    issues = body.get("issues") or []
    assert any(i.get("in") == where and i.get("name") == expected_name for i in issues), (
        "No issue in %s named %s in %r" % (where, expected_name, issues)
    )


@step(r'the response has an issue in "(?P<where>[^"]+)" named "(?P<name>[^"]+)" of type "(?P<issue_type>[^"]+)"')
def then_issue_in_name_type(context, where, name, issue_type):
    body = context.problem if context.problem is not None else json_body_of(context.resp)
    expected_name = resolve_text(context, name)
    issues = body.get("issues") or []
    assert any(
        i.get("in") == where and i.get("name") == expected_name and i.get("type") == issue_type for i in issues
    ), "No issue in %s named %s of type %s in %r" % (where, expected_name, issue_type, issues)


@step(r'the response has exactly one issue in "(?P<where>[^"]+)" named "(?P<name>[^"]+)"')
def then_one_issue(context, where, name):
    body = context.problem if context.problem is not None else json_body_of(context.resp)
    expected_name = resolve_text(context, name)
    issues = body.get("issues") or []
    matching = [i for i in issues if i.get("in") == where and i.get("name") == expected_name]
    assert len(issues) == 1 and len(matching) == 1, "Issues were %r" % issues


@step(r'the response has exactly one issue in "(?P<where>[^"]+)" named "(?P<name>[^"]+)" of type "(?P<issue_type>[^"]+)"')
def then_one_issue_type(context, where, name, issue_type):
    body = context.problem if context.problem is not None else json_body_of(context.resp)
    expected_name = resolve_text(context, name)
    issues = body.get("issues") or []
    matching = [i for i in issues if i.get("in") == where and i.get("name") == expected_name and i.get("type") == issue_type]
    assert len(issues) == 1 and len(matching) == 1, "Issues were %r" % issues


@step(r'the response has at least (?P<count>\d+) issues')
def then_at_least_issues(context, count):
    count = int(count)
    body = context.problem if context.problem is not None else json_body_of(context.resp)
    issues = body.get("issues") or []
    assert len(issues) >= count, "Expected at least %s issues, got %s" % (count, len(issues))


@step(r'every validation issue has in "body", name "vocabularyFile" and type "urn:problem-type:belgif:input-validation:invalidInput"')
def then_validation_issue_shape(context):
    body = context.problem if context.problem is not None else json_body_of(context.resp)
    issues = body.get("issues") or []
    assert issues, "Expected validation issues"
    for issue in issues:
        assert issue.get("in") == "body", issue
        assert issue.get("name") == "vocabularyFile", issue
        assert issue.get("type") == "urn:problem-type:belgif:input-validation:invalidInput", issue


@step(r'the validation report has an issue with detail "(?P<detail>.+)" and location "(?P<location>.+)"')
def then_validation_issue_detail_location(context, detail, location):
    body = context.problem if context.problem is not None else json_body_of(context.resp)
    issues = body.get("issues") or []
    expected_detail = resolve_text(context, detail)
    expected_location = resolve_text(context, location)
    assert any(
        i.get("detail") == expected_detail and i.get("location") == expected_location for i in issues
    ), "No issue with detail %r and location %r in %r" % (expected_detail, expected_location, issues)


@step(r'the validation report has an issue with detail "(?P<detail>.+)" and location starting with "(?P<location>.+)"')
def then_validation_issue_detail_location_prefix(context, detail, location):
    body = context.problem if context.problem is not None else json_body_of(context.resp)
    issues = body.get("issues") or []
    expected_detail = resolve_text(context, detail)
    expected_location = resolve_text(context, location)
    assert any(
        i.get("detail") == expected_detail and str(i.get("location", "")).startswith(expected_location) for i in issues
    ), "No issue with detail %r and location starting %r in %r" % (expected_detail, expected_location, issues)


@step(r'the validation report has an issue with detail starting with "(?P<detail>.+)" and location "(?P<location>.+)"')
def then_validation_issue_detail_prefix_location(context, detail, location):
    body = context.problem if context.problem is not None else json_body_of(context.resp)
    issues = body.get("issues") or []
    expected_detail = resolve_text(context, detail)
    expected_location = resolve_text(context, location)
    assert any(
        str(i.get("detail", "")).startswith(expected_detail) and i.get("location") == expected_location for i in issues
    ), "No issue with detail starting %r and location %r in %r" % (expected_detail, expected_location, issues)


@step(r'the validation report has a syntax issue')
def then_syntax_issue(context):
    body = context.problem if context.problem is not None else json_body_of(context.resp)
    issues = body.get("issues") or []
    assert len(issues) == 1, "Expected one syntax issue, got %r" % issues
    issue = issues[0]
    assert issue.get("in") == "body" and issue.get("name") == "vocabularyFile", issue
    assert issue.get("type") == "urn:problem-type:belgif:input-validation:invalidInput", issue
    assert str(issue.get("detail", "")).startswith("Encountered invalid Turtle syntax"), issue
    assert re.match(r"^line \d+(, column \d+)?$", str(issue.get("location", ""))), issue


@step(r'the validation report has (?P<count>\d+) issues')
def then_validation_issue_count(context, count):
    count = int(count)
    body = context.problem if context.problem is not None else json_body_of(context.resp)
    issues = body.get("issues") or []
    assert len(issues) == count, "Expected %s issues, got %s" % (count, len(issues))


@step(r'the validation report is truncated')
def then_truncated(context):
    body = context.problem if context.problem is not None else json_body_of(context.resp)
    assert body.get("truncated") is True, "Expected truncated true, got %r" % body.get("truncated")


@step(r'the validation report is not truncated')
def then_not_truncated(context):
    body = context.problem if context.problem is not None else json_body_of(context.resp)
    assert not body.get("truncated"), "Expected no truncation, got %r" % body.get("truncated")


@step(r'the validation report has no issue with detail "(?P<detail>[^"]+)"')
def then_no_validation_detail(context, detail):
    body = context.problem if context.problem is not None else json_body_of(context.resp)
    expected = resolve_text(context, detail)
    issues = body.get("issues") or []
    assert not any(i.get("detail") == expected for i in issues), "Unexpected issue %r in %r" % (expected, issues)


# ---------------------------------------------------------------------------
# Headers and content assertions


@step(r'the response header "(?P<header>[^"]+)" is "(?P<value>[^"]+)"')
def then_header_exact(context, header, value):
    actual = context.resp.headers.get(header)
    expected = resolve_text(context, value)
    assert actual == expected, "Header %s was %r, expected %r" % (header, actual, expected)


@step(r'the response header "(?P<header>[^"]+)" contains "(?P<value>[^"]+)"')
def then_header_contains(context, header, value):
    actual = context.resp.headers.get(header, "")
    expected = resolve_text(context, value)
    assert expected.lower() in actual.lower(), "Header %s was %r, expected to contain %r" % (header, actual, expected)


@step(r'the response header "(?P<header>[^"]+)" is present')
def then_header_present(context, header):
    assert header in context.resp.headers, "Header %s is missing" % header


@step(r'the response content type is "(?P<content_type>[^"]+)"')
def then_content_type(context, content_type):
    actual = context.resp.headers.get("Content-Type", "").strip()
    assert actual == content_type, "Content-Type was %r, expected %r" % (actual, content_type)


@step(r'the response body is empty')
def then_body_empty(context):
    assert context.resp.content == b"", "Expected empty body, got %r" % context.resp.content


# ---------------------------------------------------------------------------
# JSON assertions


@step(r'the response JSON field "(?P<path>[^"]+)" equals "(?P<value>[^"]+)"')
def then_json_equals(context, path, value):
    body = json_body_of(context.resp)
    exists, actual = get_json_path(body, path)
    expected = resolve_text(context, value)
    assert exists, "Field %s is absent in %r" % (path, body)
    assert compare_expected(actual, expected), "Field %s was %r, expected %r" % (path, actual, expected)


@step(r'the response JSON field "(?P<path>[^"]+)" is absent')
def then_json_absent(context, path):
    body = json_body_of(context.resp) or {}
    exists, _ = get_json_path(body, path)
    assert not exists, "Field %s should be absent in %r" % (path, body)


@step(r'the response JSON field "(?P<path>[^"]+)" is present')
def then_json_present(context, path):
    body = json_body_of(context.resp) or {}
    exists, _ = get_json_path(body, path)
    assert exists, "Field %s should be present in %r" % (path, body)


@step(r'the response JSON field "(?P<path>[^"]+)" is null')
def then_json_null(context, path):
    body = json_body_of(context.resp) or {}
    exists, actual = get_json_path(body, path)
    assert exists and actual is None, "Field %s was %r" % (path, actual)


@step(r'the response JSON field "(?P<path>[^"]+)" contains "(?P<text>[^"]+)"')
def then_json_contains(context, path, text):
    body = json_body_of(context.resp)
    exists, actual = get_json_path(body, path)
    expected = resolve_text(context, text)
    assert exists and expected in str(actual), "Field %s was %r, expected to contain %r" % (path, actual, expected)


@step(r'the response JSON field "(?P<path>[^"]+)" does not contain "(?P<text>[^"]+)"')
def then_json_not_contains(context, path, text):
    body = json_body_of(context.resp) or {}
    exists, actual = get_json_path(body, path)
    if not exists:
        return
    expected = resolve_text(context, text)
    assert expected not in str(actual), "Field %s was %r and should not contain %r" % (path, actual, expected)


@step(r'the response JSON field "(?P<path>[^"]+)" matches "(?P<pattern>[^"]+)"')
def then_json_matches(context, path, pattern):
    body = json_body_of(context.resp)
    exists, actual = get_json_path(body, path)
    assert exists, "Field %s is absent in %r" % (path, body)
    assert re.match(pattern, str(actual)), "Field %s was %r, expected pattern %r" % (path, actual, pattern)


@step(r'the response JSON field "(?P<path>[^"]+)" is not before the reference time')
def then_json_not_before_reference(context, path):
    body = json_body_of(context.resp)
    exists, actual = get_json_path(body, path)
    assert exists and actual is not None, "Field %s is absent" % path
    assert str(actual) >= context.reference_time, "%s was %s, reference %s" % (path, actual, context.reference_time)


@step(r'the response JSON array "(?P<path>[^"]+)" has (?P<count>\d+) items')
def then_json_array_count(context, path, count):
    count = int(count)
    body = json_body_of(context.resp)
    exists, actual = get_json_path(body, path)
    assert exists and isinstance(actual, list), "Field %s is not an array: %r" % (path, actual)
    assert len(actual) == count, "Array %s has %s items, expected %s" % (path, len(actual), count)


# ---------------------------------------------------------------------------
# Domain assertions


@step(r'the response is vocabulary "(?P<logical>[^"]+)" version (?P<version>\d+) with status "(?P<status>[^"]+)"')
def then_version_object(context, logical, version, status):
    version = int(version)
    actual_name = map_name(context, logical)
    body = json_body_of(context.resp)
    assert body.get("name") == actual_name, "name was %r" % body.get("name")
    assert body.get("version") == version, "version was %r" % body.get("version")
    assert body.get("status") == status, "status was %r" % body.get("status")
    assert body.get("href") == "/vocabularies/%s/versions/%s" % (actual_name, version), body.get("href")
    assert body.get("contentHref") == "%s/content/%s/versions/%s" % (context.content_base, actual_name, version), body.get("contentHref")
    assert body.get("createdBy") == admin_email(), "createdBy was %r" % body.get("createdBy")
    assert re.match(r"^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z$", str(body.get("creationDate"))), body.get("creationDate")
    assert re.match(r"^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z$", str(body.get("lastUpdateDate"))), body.get("lastUpdateDate")
    latest_href = body.get("latestVersionHref")
    assert isinstance(latest_href, str) and latest_href.startswith("/vocabularies/%s/versions/" % actual_name), (
        "latestVersionHref was %r" % latest_href
    )


@step(r'the response is the vocabulary "(?P<logical>[^"]+)" with latest version (?P<version>\d+) and status "(?P<status>[^"]+)"')
def then_vocabulary_object(context, logical, version, status):
    version = int(version)
    actual_name = map_name(context, logical)
    body = json_body_of(context.resp)
    assert body.get("name") == actual_name, "name was %r" % body.get("name")
    assert body.get("version") == version, "version was %r" % body.get("version")
    assert body.get("status") == status, "status was %r" % body.get("status")
    assert body.get("href") == "/vocabularies/%s" % actual_name, body.get("href")
    assert body.get("contentHref") == "%s/content/%s" % (context.content_base, actual_name), body.get("contentHref")
    assert body.get("createdBy") == admin_email(), "createdBy was %r" % body.get("createdBy")
    assert re.match(r"^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z$", str(body.get("creationDate"))), body.get("creationDate")
    assert re.match(r"^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z$", str(body.get("lastUpdateDate"))), body.get("lastUpdateDate")


@step(r'the response validation warnings are empty')
def then_warnings_empty(context):
    body = json_body_of(context.resp)
    assert body.get("validationWarnings") == [], "validationWarnings was %r" % body.get("validationWarnings")


@step(r'the response has (?P<count>\d+) validation warnings')
def then_warning_count(context, count):
    count = int(count)
    body = json_body_of(context.resp)
    warnings = body.get("validationWarnings")
    assert isinstance(warnings, list) and len(warnings) == count, "validationWarnings was %r" % warnings


@step(r'the response has a validation warning with code "(?P<code>[^"]+)" and location "(?P<location>[^"]+)"')
def then_warning_code_location(context, code, location):
    body = json_body_of(context.resp)
    expected_location = resolve_text(context, location)
    warnings = body.get("validationWarnings") or []
    assert any(w.get("code") == code and w.get("location") == expected_location for w in warnings), (
        "No warning %s at %r in %r" % (code, expected_location, warnings)
    )


@step(r'the response has a validation warning with code "(?P<code>[^"]+)" and description "(?P<description>[^"]+)"')
def then_warning_code_description(context, code, description):
    body = json_body_of(context.resp)
    expected_description = resolve_text(context, description)
    warnings = body.get("validationWarnings") or []
    assert any(w.get("code") == code and w.get("description") == expected_description for w in warnings), (
        "No warning %s with %r in %r" % (code, expected_description, warnings)
    )


@step(r'the response has a validation warning with code "(?P<code>[^"]+)" whose description contains "(?P<text>[^"]+)"')
def then_warning_code_description_contains(context, code, text):
    body = json_body_of(context.resp)
    expected = resolve_text(context, text)
    warnings = body.get("validationWarnings") or []
    assert any(w.get("code") == code and expected in str(w.get("description", "")) for w in warnings), (
        "No warning %s containing %r in %r" % (code, expected, warnings)
    )


@step(r'the response has no validation warning with code "(?P<code>[^"]+)"')
def then_no_warning_code(context, code):
    body = json_body_of(context.resp)
    warnings = body.get("validationWarnings") or []
    assert not any(w.get("code") == code for w in warnings), "Unexpected warning %s in %r" % (code, warnings)


@step(r'the response is the external vocabulary "(?P<logical>[^"]+)" with namespaceUri "(?P<namespace>[^"]+)" and aliasUris "(?P<aliases>[^"]*)"')
def then_external_object(context, logical, namespace, aliases):
    actual_name = map_name(context, logical)
    body = json_body_of(context.resp)
    assert body.get("name") == actual_name, "name was %r" % body.get("name")
    assert body.get("href") == "/external-vocabularies/%s" % actual_name, body.get("href")
    assert body.get("namespaceUri") == resolve_text(context, namespace), body.get("namespaceUri")
    expected_aliases = [resolve_text(context, a) for a in parse_aliases(context, aliases)]
    assert body.get("aliasUris") == expected_aliases, "aliasUris was %r, expected %r" % (body.get("aliasUris"), expected_aliases)
    assert body.get("createdBy") == admin_email(), "createdBy was %r" % body.get("createdBy")
    assert re.match(r"^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z$", str(body.get("creationDate"))), body.get("creationDate")


@step(r'the response items contain vocabulary "(?P<logical>[^"]+)"')
def then_items_contain(context, logical):
    actual = map_name(context, logical)
    body = json_body_of(context.resp) or {}
    items = body.get("items") or []
    assert any(item.get("name") == actual for item in items), "Item %s not in %r" % (actual, items)


@step(r'the response items do not contain vocabulary "(?P<logical>[^"]+)"')
def then_items_not_contain(context, logical):
    actual = map_name(context, logical)
    body = json_body_of(context.resp) or {}
    items = body.get("items") or []
    assert not any(item.get("name") == actual for item in items), "Item %s unexpectedly in %r" % (actual, items)


@step(r'no vocabulary with name filter "(?P<value>[^"]+)" is found')
def then_no_vocab_filter(context, value):
    value = resolve_text(context, value)
    resp = request(context, "GET", "/vocabularies?name=%s" % urllib.parse.quote(value, safe=""), auth="admin")
    assert resp.status_code == 200, resp.text
    body = resp.json()
    assert body.get("total") == 0 and body.get("items") == [], "Unexpected vocabularies: %r" % body


@step(r'no vocabulary was stored with the scenario prefix')
def then_no_scenario_vocab(context):
    resp = request(context, "GET", "/vocabularies?name=%s" % context.run_prefix, auth="admin")
    assert resp.status_code == 200, resp.text
    body = resp.json()
    assert body.get("total") == 0 and body.get("items") == [], "Unexpected vocabularies: %r" % body


@step(r'the vocabulary "(?P<logical>[^"]+)" is not stored')
def then_vocab_not_stored(context, logical):
    actual = map_name(context, logical)
    resp = request(context, "GET", "/vocabularies?name=%s" % urllib.parse.quote(actual, safe=""), auth="admin")
    assert resp.status_code == 200, resp.text
    body = resp.json()
    assert body.get("total") == 0 and body.get("items") == [], "Unexpected vocabularies: %r" % body


@step(r'the response is the latest content of vocabulary "(?P<logical>[^"]+)"')
def then_latest_content(context, logical):
    actual = map_name(context, logical)
    _assert_content_response(context, actual, None)


@step(r'the response is the content of vocabulary "(?P<logical>[^"]+)" version (?P<version>\d+)')
def then_version_content(context, logical, version):
    version = int(version)
    actual = map_name(context, logical)
    _assert_content_response(context, actual, version)


def _assert_content_response(context, actual, version):
    resp = context.resp
    assert resp.status_code == 200, "Expected 200, got %s: %s" % (resp.status_code, resp.text)
    assert resp.headers.get("Content-Type", "").strip() == "text/turtle", (
        "Content-Type was %r" % resp.headers.get("Content-Type")
    )
    if version is None:
        expected_filename = "%s.ttl" % actual
        expected_bytes = context.files_latest.get(actual)
    else:
        expected_filename = "%s-v%s.ttl" % (actual, version)
        expected_bytes = context.files.get((actual, version))
    disposition = resp.headers.get("Content-Disposition", "")
    assert "attachment" in disposition.lower(), "Content-Disposition was %r" % disposition
    assert re.search(r'filename\*?=(?:"%s"|%s)(?:;|$)' % (re.escape(expected_filename), re.escape(expected_filename)), disposition, re.I), (
        "Content-Disposition %r lacks filename %r" % (disposition, expected_filename)
    )
    assert expected_bytes is not None, "No stored bytes for %s %s" % (actual, version)
    assert resp.content == expected_bytes, "Content bytes differ for %s %s" % (actual, version)


@step(r'the response is the content of external vocabulary "(?P<logical>[^"]+)"')
def then_external_content(context, logical):
    actual = map_name(context, logical)
    resp = context.resp
    assert resp.status_code == 200, "Expected 200, got %s: %s" % (resp.status_code, resp.text)
    assert resp.headers.get("Content-Type", "").strip() == "text/turtle", (
        "Content-Type was %r" % resp.headers.get("Content-Type")
    )
    expected_filename = "%s.ttl" % actual
    disposition = resp.headers.get("Content-Disposition", "")
    assert "attachment" in disposition.lower(), "Content-Disposition was %r" % disposition
    assert re.search(r'filename\*?=(?:"%s"|%s)(?:;|$)' % (re.escape(expected_filename), re.escape(expected_filename)), disposition, re.I), (
        "Content-Disposition %r lacks filename %r" % (disposition, expected_filename)
    )
    expected_bytes = context.ext_files.get(actual)
    assert expected_bytes is not None, "No stored external bytes for %s" % actual
    assert resp.content == expected_bytes, "External content bytes differ for %s" % actual


# ---------------------------------------------------------------------------
# Paging and ordering assertions


@step(r'the response has paging page (?P<page>\d+), pageSize (?P<page_size>\d+), total (?P<total>\d+), totalPages (?P<total_pages>\d+)')
def then_paging(context, page, page_size, total, total_pages):
    page, page_size, total, total_pages = int(page), int(page_size), int(total), int(total_pages)
    body = json_body_of(context.resp)
    assert body.get("page") == page, "page was %r" % body.get("page")
    assert body.get("pageSize") == page_size, "pageSize was %r" % body.get("pageSize")
    assert body.get("total") == total, "total was %r" % body.get("total")
    assert body.get("totalPages") == total_pages, "totalPages was %r" % body.get("totalPages")


@step(r'the response has no paging links')
def then_no_paging_links(context):
    body = json_body_of(context.resp) or {}
    for key in ("self", "first", "prev", "next", "last"):
        assert key not in body, "Unexpected paging link %s: %r" % (key, body.get(key))


@step(r'the response paging link "(?P<link>[^"]+)" is present')
def then_paging_present(context, link):
    body = json_body_of(context.resp) or {}
    assert body.get(link), "Paging link %s is absent in %r" % (link, body)


@step(r'the response paging link "(?P<link>[^"]+)" is absent')
def then_paging_absent(context, link):
    body = json_body_of(context.resp) or {}
    assert not body.get(link), "Paging link %s is present: %r" % (link, body.get(link))


@step(r'the response paging link "(?P<link>[^"]+)" equals "(?P<value>[^"]+)"')
def then_paging_equals(context, link, value):
    body = json_body_of(context.resp) or {}
    expected = resolve_text(context, value)
    assert body.get(link) == expected, "Paging link %s was %r, expected %r" % (link, body.get(link), expected)


@step(r'every paging link carries page and pageSize as its first two parameters')
def then_paging_link_order(context):
    body = json_body_of(context.resp) or {}
    found = 0
    for key in ("self", "first", "prev", "next", "last"):
        link = body.get(key)
        if not link:
            continue
        found += 1
        query = urllib.parse.urlparse(link).query
        pairs = urllib.parse.parse_qsl(query, keep_blank_values=True)
        names = [p[0] for p in pairs]
        assert names[:2] == ["page", "pageSize"], "Link %s has parameter order %r" % (key, names)
    assert found > 0, "No paging links found"


@step(r'every paging link keeps parameter "(?P<name>[^"]+)" with value "(?P<value>[^"]+)"')
def then_paging_keeps(context, name, value):
    body = json_body_of(context.resp) or {}
    expected = resolve_text(context, value)
    found = 0
    for key in ("self", "first", "prev", "next", "last"):
        link = body.get(key)
        if not link:
            continue
        found += 1
        query = urllib.parse.urlparse(link).query
        pairs = dict(urllib.parse.parse_qsl(query, keep_blank_values=True))
        assert pairs.get(name) == expected, "Link %s lacks %s=%s: %r" % (key, name, expected, link)
    assert found > 0, "No paging links found"


@step(r'the response items are ordered by "(?P<field>[^"]+)" ascending')
def then_items_ordered_asc(context, field):
    _assert_items_ordered(context, field, reverse=False)


@step(r'the response items are ordered by "(?P<field>[^"]+)" descending')
def then_items_ordered_desc(context, field):
    _assert_items_ordered(context, field, reverse=True)


def _assert_items_ordered(context, field, reverse):
    body = json_body_of(context.resp) or {}
    items = body.get("items") or []
    key_map = {
        "name": "name",
        "status": "status",
        "creationDate": "creationDate",
        "lastUpdated": "lastUpdateDate",
        "lastUpdateDate": "lastUpdateDate",
        "version": "version",
    }
    key = key_map.get(field, field)
    values = [item.get(key) for item in items]
    expected = sorted(values, reverse=reverse)
    assert values == expected, "Items not ordered by %s %s: %r" % (field, "descending" if reverse else "ascending", values)


# ---------------------------------------------------------------------------
# Concurrency steps


def _parallel_post_versions(context, logical, count):
    count = int(count)
    name = map_name(context, logical)
    barrier = threading.Barrier(count)
    results = [None] * count

    def worker(index):
        token = token_for_mode("admin")
        file_bytes = unique_turtle_bytes("parallel%d" % index)
        files = [
            ("description", (None, "Parallel description %d" % index)),
            ("changelog", (None, "Parallel change %d" % index)),
            ("vocabularyFile", ("vocab.ttl", file_bytes, "text/turtle")),
        ]
        barrier.wait()
        resp = requests.post(
            context.base_url.rstrip("/") + "/vocabularies/%s/versions" % name,
            headers={"Authorization": "Bearer " + token},
            files=files,
            timeout=90,
        )
        results[index] = resp

    threads = [threading.Thread(target=worker, args=(i,)) for i in range(count)]
    for thread in threads:
        thread.start()
    for thread in threads:
        thread.join()
    context.parallel_responses = results


@step(r'I send (?P<count>\d+) new versions of "(?P<logical>[^"]+)" in parallel')
def when_parallel_versions(context, count, logical):
    _parallel_post_versions(context, logical, int(count))


@step(r'all parallel version creations succeeded with versions (?P<start>\d+) to (?P<end>\d+)')
def then_parallel_versions(context, start, end):
    start, end = int(start), int(end)
    responses = context.parallel_responses
    assert all(r is not None for r in responses), "A parallel request failed"
    statuses = [r.status_code for r in responses]
    assert statuses == [201] * len(responses), "Statuses were %r: %r" % (statuses, [r.text for r in responses if r.status_code != 201])
    bodies = [r.json() for r in responses]
    versions = sorted(b["version"] for b in bodies)
    assert versions == list(range(start, end + 1)), "Versions were %r" % versions
    locations = [r.headers.get("Location") for r in responses]
    assert len(set(locations)) == len(locations), "Locations not distinct: %r" % locations


@step(r'I send two identical status changes to vocabulary "(?P<logical>[^"]+)" in parallel')
def when_parallel_patch(context, logical):
    name = map_name(context, logical)
    barrier = threading.Barrier(2)
    results = [None, None]

    def worker(index):
        token = token_for_mode("admin")
        barrier.wait()
        resp = requests.patch(
            context.base_url.rstrip("/") + "/vocabularies/%s" % name,
            headers={"Authorization": "Bearer " + token, "Content-Type": "application/json"},
            data=json.dumps({"status": "DEPRECATED"}).encode("utf-8"),
            timeout=60,
        )
        results[index] = resp

    threads = [threading.Thread(target=worker, args=(i,)) for i in range(2)]
    for thread in threads:
        thread.start()
    for thread in threads:
        thread.join()
    context.parallel_responses = results


@step(r'the two parallel status changes returned one 200 and one 409')
def then_parallel_patch(context):
    statuses = sorted(r.status_code for r in context.parallel_responses if r is not None)
    assert statuses == [200, 409], "Statuses were %r: %r" % (
        statuses,
        [r.text for r in context.parallel_responses if r is not None],
    )
    for resp in context.parallel_responses:
        if resp.status_code == 409:
            body = resp.json()
            assert body.get("type") == "urn:problem-type:simpl:conflict", body
            assert body.get("detail") == "Vocabulary is already in status DEPRECATED", body


@step(r'I send two vocabulary creations with the same name "(?P<logical>[^"]+)" in parallel')
def when_parallel_create(context, logical):
    name = map_name(context, logical)
    barrier = threading.Barrier(2)
    results = [None, None]

    def worker(index):
        token = token_for_mode("admin")
        file_bytes = unique_turtle_bytes("parallelcreate%d" % index)
        files = [
            ("name", (None, name)),
            ("description", (None, "Parallel create description %d" % index)),
            ("changelog", (None, "Initial version.")),
            ("vocabularyFile", ("vocab.ttl", file_bytes, "text/turtle")),
        ]
        barrier.wait()
        resp = requests.post(
            context.base_url.rstrip("/") + "/vocabularies",
            headers={"Authorization": "Bearer " + token},
            files=files,
            timeout=90,
        )
        results[index] = resp

    threads = [threading.Thread(target=worker, args=(i,)) for i in range(2)]
    for thread in threads:
        thread.start()
    for thread in threads:
        thread.join()
    context.parallel_responses = results


@step(r'the two parallel creations returned one 201 and one 409')
def then_parallel_create(context):
    statuses = sorted(r.status_code for r in context.parallel_responses if r is not None)
    assert statuses == [201, 409], "Statuses were %r: %r" % (
        statuses,
        [r.text for r in context.parallel_responses if r is not None],
    )
    for resp in context.parallel_responses:
        if resp.status_code == 409:
            body = resp.json()
            assert body.get("type") == "urn:problem-type:simpl:conflict", body


@step(r'five vocabulary creations are sent at the same time')
def when_fifth_upload(context):
    last_results = None
    for attempt in range(3):
        barrier = threading.Barrier(5)
        results = [None] * 5

        def worker(index):
            token = token_for_mode("admin")
            name = "%sSlot%d%s" % (context.run_prefix, attempt, index)
            if index < 4:
                file_bytes = large_turtle_bytes(4 * 1024 * 1024)
            else:
                file_bytes = valid_turtle_bytes()
            files = [
                ("name", (None, name)),
                ("description", (None, "Slot test %d" % index)),
                ("changelog", (None, "Initial version.")),
                ("vocabularyFile", ("vocab.ttl", file_bytes, "text/turtle")),
            ]
            barrier.wait()
            resp = requests.post(
                context.base_url.rstrip("/") + "/vocabularies",
                headers={"Authorization": "Bearer " + token},
                files=files,
                timeout=120,
            )
            results[index] = resp

        threads = [threading.Thread(target=worker, args=(i,)) for i in range(5)]
        for thread in threads:
            thread.start()
        for thread in threads:
            thread.join()
        last_results = results
        statuses = sorted(r.status_code for r in results)
        if statuses == [201, 201, 201, 201, 503]:
            break
    context.parallel_responses = last_results


@step(r'four uploads succeeded and the fifth got the upload slot 503')
def then_fifth_upload(context):
    responses = context.parallel_responses
    assert all(r is not None for r in responses), "A parallel upload failed"
    statuses = sorted(r.status_code for r in responses)
    assert statuses == [201, 201, 201, 201, 503], "Statuses were %r: %r" % (
        statuses,
        [r.text[:200] for r in responses],
    )
    resp = [r for r in responses if r.status_code == 503][0]
    assert resp.headers.get("Content-Type", "").split(";")[0].strip().lower() == "application/problem+json", resp.headers
    body = resp.json()
    assert body.get("type") == "urn:problem-type:belgif:serviceUnavailable", body
    assert body.get("title") == "Service Unavailable", body
    assert body.get("detail") == "Too many uploads in progress. Retry later.", body
    assert resp.headers.get("Retry-After") == "5", resp.headers


# ---------------------------------------------------------------------------
# Health


@step(r'the health status is "(?P<status>[^"]+)"')
def then_health_status(context, status):
    body = json_body_of(context.resp)
    assert body == {"status": status} or body.get("status") == status, "Health body was %r" % body


# ---------------------------------------------------------------------------
# Additional list, external, search and protocol steps


@step(r'I request the vocabulary list with the scenario prefix in lower case as name filter')
def step_list_lower_prefix(context):
    request(context, "GET", "/vocabularies?name=%s" % context.run_prefix.lower())


def _stored_body(context, logical):
    actual = map_name(context, logical)
    entry = context.data.get(actual) or {}
    body = entry.get("body")
    if not body:
        resp = request(context, "GET", "/vocabularies/%s/versions/1" % actual, auth="admin")
        if resp.status_code != 200:
            raise AssertionError("Cannot read stored version for %s: %s %s" % (actual, resp.status_code, resp.text))
        body = resp.json()
    return actual, body


@step(r'I request the vocabulary list for this scenario with the creationDate day of "(?P<logical>[^"]+)"')
def step_list_creation_day(context, logical):
    actual, body = _stored_body(context, logical)
    day = body["creationDate"][:10]
    request(context, "GET", "/vocabularies?name=%s&creationDate=%s" % (context.run_prefix, day), auth="admin")


@step(r'I request the vocabulary list for this scenario with the creationDate date-time of "(?P<logical>[^"]+)" without offset')
def step_list_creation_datetime(context, logical):
    actual, body = _stored_body(context, logical)
    value = body["creationDate"]
    if value.endswith("Z"):
        value = value[:-1]
    request(context, "GET", "/vocabularies?name=%s&creationDate=%s" % (context.run_prefix, value), auth="admin")


@step(r'I request the vocabulary list for this scenario with the lastUpdated day of "(?P<logical>[^"]+)"')
def step_list_lastupdated_day(context, logical):
    actual, body = _stored_body(context, logical)
    day = body["lastUpdateDate"][:10]
    request(context, "GET", "/vocabularies?name=%s&lastUpdated=%s" % (context.run_prefix, day), auth="admin")


@step(r'a store internal error is injected')
def step_store_error_injected(context):
    reason = "D179: no fault injection; the 500 handler is covered by unit tests"
    if hasattr(context.scenario, "skip"):
        context.scenario.skip(reason)
    raise AssertionError(reason)


@step(r'I request the vocabulary of "(?P<logical>[^"]+)" with its name in different case')
def step_get_vocab_different_case(context, logical):
    actual = map_name(context, logical)
    variant = actual[:1] + actual[1:].swapcase()
    request(context, "GET", "/vocabularies/%s" % variant)


@step(r'I remember the response JSON field "(?P<path>[^"]+)" as "(?P<key>[^"]+)"')
def step_remember_field(context, path, key):
    body = json_body_of(context.resp)
    exists, value = get_json_path(body, path)
    assert exists, "Field %s is absent in %r" % (path, body)
    if not hasattr(context, "remembered") or context.remembered is None:
        context.remembered = {}
    context.remembered[key] = value


@step(r'the response JSON field "(?P<path>[^"]+)" equals the remembered value "(?P<key>[^"]+)"')
def step_equals_remembered(context, path, key):
    body = json_body_of(context.resp)
    exists, value = get_json_path(body, path)
    assert exists, "Field %s is absent in %r" % (path, body)
    assert value == context.remembered.get(key), "Field %s was %r, remembered %r" % (
        path,
        value,
        context.remembered.get(key),
    )


@step(r'I request the external vocabulary "(?P<logical>[^"]+)"')
def step_get_external(context, logical):
    request(context, "GET", "/external-vocabularies/%s" % map_name(context, logical))


@step(r'I request the content of external vocabulary "(?P<logical>[^"]+)"')
def step_get_external_content(context, logical):
    request(context, "GET", "/external-vocabularies/%s/content" % map_name(context, logical))


@step(r'I register external vocabulary "(?P<logical>[^"]+)" with (?P<count>\d+) aliasUris and namespaceUri "(?P<namespace>[^"]+)"')
def step_register_external_many_aliases(context, logical, count, namespace):
    count = int(count)
    name = map_name(context, logical)
    ns = resolve_text(context, namespace)
    fields = [
        ("name", (None, name)),
        ("namespaceUri", (None, ns)),
    ]
    for index in range(count):
        fields.append(("aliasUris", (None, "%s-alias-%d" % (ns.rstrip("/"), index))))
    fields.append(("vocabularyFile", ("ext.ttl", valid_turtle_bytes(), "text/turtle")))
    resp = request(context, "POST", "/external-vocabularies", files=fields)
    record_upload(context, "/external-vocabularies", fields)
    return resp


@step(r'I send a POST request to "(?P<path>[^"]+)" with content type "(?P<content_type>[^"]+)", Accept "(?P<accept>[^"]+)" and body')
def step_post_raw_accept(context, path, content_type, accept):
    request(
        context,
        "POST",
        path,
        headers={"Content-Type": content_type, "Accept": accept},
        content=resolve_text(context, context.text).encode("utf-8"),
    )


@step(r'I send a PATCH request to "(?P<path>[^"]+)" with content type "(?P<content_type>[^"]+)" and body')
def step_patch_raw(context, path, content_type):
    request(
        context,
        "PATCH",
        path,
        headers={"Content-Type": content_type},
        content=resolve_text(context, context.text).encode("utf-8"),
    )


@step(r'I send a JSON body of (?P<size>\d+) bytes to "(?P<path>[^"]+)"')
def step_json_body_size(context, size, path):
    size = int(size)
    body = '{"items":[' + (" " * max(0, size - 12)) + "]}"
    request(
        context,
        "POST",
        path,
        headers={"Content-Type": "application/json"},
        content=body.encode("utf-8"),
    )


@step(r'I search internal vocabularies with (?P<count>\d+) references to "(?P<logical>[^"]+)"')
def step_search_internal_many(context, count, logical):
    count = int(count)
    name = map_name(context, logical)
    payload = {"items": [{"name": name} for _ in range(count)]}
    request(context, "POST", "/vocabularies/searches", json_body=payload)


@step(r'I search external vocabularies with (?P<ns_count>\d+) namespaceUris and (?P<alias_count>\d+) aliasUris')
def step_search_external_arrays_both(context, ns_count, alias_count):
    ns_count, alias_count = int(ns_count), int(alias_count)
    payload = {
        "namespaceUris": ["https://example.org/%s/ns-%d" % (context.run_prefix, i) for i in range(ns_count)],
        "aliasUris": ["https://example.org/%s/alias-%d" % (context.run_prefix, i) for i in range(alias_count)],
    }
    request(context, "POST", "/external-vocabulary/searches", json_body=payload)


@step(r'I search external vocabularies with (?P<ns_count>\d+) namespaceUris')
def step_search_external_namespace_arrays(context, ns_count):
    ns_count = int(ns_count)
    payload = {
        "namespaceUris": ["https://example.org/%s/ns-%d" % (context.run_prefix, i) for i in range(ns_count)]
    }
    request(context, "POST", "/external-vocabulary/searches", json_body=payload)


@step(r'I create a vocabulary with (?P<count>\d+) semantic errors')
def step_create_many_semantic_errors(context, count):
    count = int(count)
    name = map_name(context, "ManySemanticErrors")
    lines = [
        "@prefix skos: <http://www.w3.org/2004/02/skos/core#> .",
        "@prefix ex: <https://example.org/many#> .",
    ]
    for index in range(count):
        lines.append('ex:s%04d skos:prefLabel "A"@en, "B"@en .' % index)
    file_bytes = ("\n".join(lines) + "\n").encode("utf-8")
    files = [
        ("name", (None, name)),
        ("description", (None, "Many semantic errors")),
        ("changelog", (None, "Initial version.")),
        ("vocabularyFile", ("vocab.ttl", file_bytes, "text/turtle")),
    ]
    request(context, "POST", "/vocabularies", files=files)


@step(r'the response header "(?P<header>[^"]+)" is absent')
def step_header_absent(context, header):
    assert header not in context.resp.headers, "Header %s is present: %r" % (header, context.resp.headers.get(header))


@step(r'the response has an issue in "(?P<where>[^"]+)"')
def step_issue_in_where(context, where):
    body = context.problem if context.problem is not None else json_body_of(context.resp)
    issues = body.get("issues") or []
    assert any(i.get("in") == where for i in issues), "No issue in %s in %r" % (where, issues)


@step(r'the request completed within (?P<seconds>\d+) seconds')
def step_elapsed_within(context, seconds):
    seconds = int(seconds)
    assert context.last_elapsed is not None, "No request timing captured"
    assert context.last_elapsed <= seconds, "Request took %.2f s, limit %s s" % (context.last_elapsed, seconds)


@step(r'a status change receipt can be aged past one hour')
def step_receipt_age(context):
    context.scenario.skip("D176 needs a short receipt retention setting (for example RECEIPT_TTL_SECONDS) in the build profile")


@step(r'the status change receipt is removed after the later write')
def step_receipt_removed(context):
    context.scenario.skip("D176 needs a short receipt retention setting in the build profile")


# ---------------------------------------------------------------------------
# Review fixes: state snapshots, date filters, access matrix and limit steps


def _fetch_vocab_state(context, actual):
    resp = request(context, "GET", "/vocabularies/%s" % actual, auth="admin")
    assert resp.status_code == 200, resp.text
    vocab = resp.json()
    versions = []
    page = 1
    while True:
        r = request(
            context,
            "GET",
            "/vocabularies/%s/versions?page=%d&pageSize=100" % (actual, page),
            auth="admin",
        )
        assert r.status_code == 200, r.text
        body = r.json()
        items = body.get("items") or []
        versions.extend(items)
        if not items or len(versions) >= body.get("total", 0):
            break
        page += 1
    contents = {}
    for item in versions:
        version = int(item["version"])
        r = request(context, "GET", "/content/%s/versions/%s" % (actual, version), auth="admin")
        assert r.status_code == 200, r.text
        contents[version] = r.content
    return {"vocab": vocab, "versions": versions, "contents": contents}


@step(r'the current state of vocabulary "(?P<logical>[^"]+)" is remembered as "(?P<key>[^"]+)"')
def given_remember_vocab_state(context, logical, key):
    actual = map_name(context, logical)
    if not hasattr(context, "snapshots") or context.snapshots is None:
        context.snapshots = {}
    context.snapshots[key] = _fetch_vocab_state(context, actual)


@step(r'the vocabulary "(?P<logical>[^"]+)" matches the remembered state "(?P<key>[^"]+)"')
def then_vocab_matches_state(context, logical, key):
    actual = map_name(context, logical)
    expected = context.snapshots[key]
    actual_state = _fetch_vocab_state(context, actual)
    assert actual_state == expected, (
        "State changed for %s: expected %r, got %r" % (actual, expected, actual_state)
    )


@step(r'the version "(?P<version>\d+)" of vocabulary "(?P<logical>[^"]+)" metadata is remembered as "(?P<key>[^"]+)"')
def given_remember_version_meta(context, version, logical, key):
    version = int(version)
    actual = map_name(context, logical)
    resp = request(context, "GET", "/vocabularies/%s/versions/%s" % (actual, version), auth="admin")
    assert resp.status_code == 200, resp.text
    content = request(context, "GET", "/content/%s/versions/%s" % (actual, version), auth="admin")
    assert content.status_code == 200, content.text
    if not hasattr(context, "snapshots") or context.snapshots is None:
        context.snapshots = {}
    context.snapshots[key] = {"meta": resp.json(), "content": content.content}


@step(r'the version "(?P<version>\d+)" of vocabulary "(?P<logical>[^"]+)" matches remembered metadata "(?P<key>[^"]+)" except status, lastUpdateDate and latestVersionHref')
def then_version_meta_matches(context, version, logical, key):
    version = int(version)
    actual = map_name(context, logical)
    expected = context.snapshots[key]
    resp = request(context, "GET", "/vocabularies/%s/versions/%s" % (actual, version), auth="admin")
    assert resp.status_code == 200, resp.text
    meta = resp.json()
    ignored = {"status", "lastUpdateDate", "latestVersionHref"}
    got = {k: v for k, v in meta.items() if k not in ignored}
    want = {k: v for k, v in expected["meta"].items() if k not in ignored}
    assert got == want, "Version metadata changed: expected %r, got %r" % (want, got)
    content = request(context, "GET", "/content/%s/versions/%s" % (actual, version), auth="admin")
    assert content.status_code == 200, content.text
    assert content.content == expected["content"], "Version content changed"


@step(r'no vocabulary named "(?P<logical>[^"]+)" was stored')
def then_no_named_vocab(context, logical):
    actual = map_name(context, logical)
    resp = request(context, "GET", "/vocabularies?name=%s" % urllib.parse.quote(actual, safe=""), auth="admin")
    assert resp.status_code == 200, resp.text
    items = resp.json().get("items") or []
    assert not any(i.get("name") == actual for i in items), "Unexpected vocabulary %s in %r" % (actual, items)


@step(r'no vocabulary with raw name "(?P<raw>[^"]+)" was stored')
def then_no_raw_named_vocab(context, raw):
    actual = resolve_text(context, raw)
    resp = request(context, "GET", "/vocabularies?name=%s" % urllib.parse.quote(actual, safe=""), auth="admin")
    assert resp.status_code == 200, resp.text
    items = resp.json().get("items") or []
    assert not any(i.get("name") == actual for i in items), "Unexpected vocabulary %s in %r" % (actual, items)


@step(r'I create a vocabulary with a unique 3-character name')
def when_create_unique_min_name(context):
    last = None
    for _ in range(50):
        name = random.choice(string.ascii_uppercase) + "".join(
            random.choice(string.ascii_letters + string.digits) for _ in range(2)
        )
        files = [
            ("name", (None, name)),
            ("description", (None, "Minimum name length")),
            ("changelog", (None, "Initial version.")),
            ("vocabularyFile", ("vocab.ttl", valid_turtle_bytes(), "text/turtle")),
        ]
        resp = request(context, "POST", "/vocabularies", files=files)
        last = resp
        if resp.status_code == 201:
            record_upload(context, "/vocabularies", files)
            return
        if resp.status_code != 409:
            break
    raise AssertionError("Could not allocate a unique 3-character name: %s %s" % (
        last.status_code if last is not None else None, last.text if last is not None else ""))


def _stored_vocab_body(context, logical):
    actual = map_name(context, logical)
    resp = request(context, "GET", "/vocabularies/%s" % actual, auth="admin")
    if resp.status_code != 200:
        raise AssertionError("Cannot read stored vocabulary for %s: %s %s" % (actual, resp.status_code, resp.text))
    return actual, resp.json()


def _parse_utc(value):
    return dt.datetime.strptime(value, "%Y-%m-%dT%H:%M:%SZ").replace(tzinfo=dt.timezone.utc)


def _query_date(context, field, logical, mode):
    actual, body = _stored_body(context, logical) if field == "creationDate" else _stored_vocab_body(context, logical)
    value = body[field]
    moment = _parse_utc(value)
    if mode == "day_plus_one":
        value = (moment.date() + dt.timedelta(days=1)).isoformat()
    elif mode == "second_plus_one":
        value = (moment + dt.timedelta(seconds=1)).strftime("%Y-%m-%dT%H:%M:%SZ")
    elif mode == "offset":
        value = moment.astimezone(dt.timezone(dt.timedelta(hours=1))).strftime("%Y-%m-%dT%H:%M:%S+01:00")
    elif mode == "day":
        value = moment.date().isoformat()
    elif mode == "exact":
        value = moment.strftime("%Y-%m-%dT%H:%M:%SZ")
    else:
        raise AssertionError("Unknown date mode %s" % mode)
    request(
        context,
        "GET",
        "/vocabularies?name=%s&%s=%s" % (context.run_prefix, field, value),
        auth="admin",
    )


@step(r'I request the vocabulary list for this scenario with the creationDate date-time of "(?P<logical>[^"]+)" with offset "\+01:00"')
def step_creation_datetime_offset(context, logical):
    _query_date(context, "creationDate", logical, "offset")


@step(r'I request the vocabulary list for this scenario with the creationDate date-time of "(?P<logical>[^"]+)" plus one second')
def step_creation_datetime_plus_second(context, logical):
    _query_date(context, "creationDate", logical, "second_plus_one")


@step(r'I request the vocabulary list for this scenario with the creationDate day of "(?P<logical>[^"]+)" plus one day')
def step_creation_day_plus_one(context, logical):
    _query_date(context, "creationDate", logical, "day_plus_one")


@step(r'I request the vocabulary list for this scenario with the lastUpdated date-time of "(?P<logical>[^"]+)"')
def step_lastupdated_datetime(context, logical):
    _query_date(context, "lastUpdateDate", logical, "exact")


@step(r'I request the vocabulary list for this scenario with the lastUpdated date-time of "(?P<logical>[^"]+)" with offset "\+01:00"')
def step_lastupdated_datetime_offset(context, logical):
    _query_date(context, "lastUpdateDate", logical, "offset")


@step(r'I request the vocabulary list for this scenario with the lastUpdated date-time of "(?P<logical>[^"]+)" plus one second')
def step_lastupdated_datetime_plus_second(context, logical):
    _query_date(context, "lastUpdateDate", logical, "second_plus_one")


@step(r'I request the vocabulary list for this scenario with the lastUpdated day of "(?P<logical>[^"]+)" plus one day')
def step_lastupdated_day_plus_one(context, logical):
    _query_date(context, "lastUpdateDate", logical, "day_plus_one")


@step(r'I request every page of the external vocabulary list with pageSize 100')
def when_external_list_all(context):
    items = []
    first = None
    page = 1
    while True:
        resp = request(
            context,
            "GET",
            "/external-vocabularies?page=%d&pageSize=100" % page,
            auth="admin",
        )
        assert resp.status_code == 200, resp.text
        if first is None:
            first = resp
        body = resp.json()
        page_items = body.get("items") or []
        items.extend(page_items)
        if not page_items or len(items) >= body.get("total", 0):
            break
        page += 1
    context.external_all_items = items
    context.resp = first


@step(r'the read external vocabulary list contains vocabulary "(?P<logical>[^"]+)"')
def then_external_all_contains(context, logical):
    actual = map_name(context, logical)
    assert any(i.get("name") == actual for i in context.external_all_items), (
        "Item %s not in all external pages" % actual
    )


@step(r'the read external vocabulary list is ordered by name ascending')
def then_external_all_ordered(context):
    names = [i.get("name") for i in context.external_all_items]
    assert names == sorted(names), "External list not in name order across pages: %r" % names


def _matrix_operations(context):
    actual = map_name(context, "AccessAll")
    ext = map_name(context, "AccessAllExt")
    ns = resolve_text(context, "https://example.org/{run}/access-all-ext")
    valid = valid_turtle_bytes()
    new_vocab = "%sAccessNew%s" % (context.run_prefix, uuid.uuid4().hex[:6].upper())
    new_ext = "%sAccessExtNew%s" % (context.run_prefix, uuid.uuid4().hex[:6].upper())
    new_ns = "https://example.org/%s/access-new-%s" % (context.run_prefix, uuid.uuid4().hex[:6])
    version_files = [
        ("description", (None, "Access matrix version")),
        ("changelog", (None, "Access matrix change")),
        ("vocabularyFile", ("vocab.ttl", valid, "text/turtle")),
    ]
    create_files = [
        ("name", (None, new_vocab)),
        ("description", (None, "Access matrix create")),
        ("changelog", (None, "Initial version.")),
        ("vocabularyFile", ("vocab.ttl", valid, "text/turtle")),
    ]
    ext_files = [
        ("name", (None, new_ext)),
        ("namespaceUri", (None, new_ns)),
        ("vocabularyFile", ("ext.ttl", valid, "text/turtle")),
    ]
    return [
        ("GET /vocabularies", "GET", "/vocabularies", {}, True),
        ("POST /vocabularies", "POST", "/vocabularies", {"files": create_files}, False),
        ("GET /vocabularies/{vocabularyName}", "GET", "/vocabularies/%s" % actual, {}, True),
        ("PATCH /vocabularies/{vocabularyName}", "PATCH", "/vocabularies/%s" % actual, {"json_body": {"status": "DEPRECATED"}}, False),
        ("GET /vocabularies/{vocabularyName}/versions", "GET", "/vocabularies/%s/versions" % actual, {}, True),
        ("POST /vocabularies/{vocabularyName}/versions", "POST", "/vocabularies/%s/versions" % actual, {"files": version_files}, False),
        ("GET /vocabularies/{vocabularyName}/versions/{version}", "GET", "/vocabularies/%s/versions/1" % actual, {}, True),
        ("PATCH /vocabularies/{vocabularyName}/versions/{version}", "PATCH", "/vocabularies/%s/versions/1" % actual, {"json_body": {"status": "DEPRECATED"}}, False),
        ("GET /content/{vocabularyName}", "GET", "/content/%s" % actual, {}, True),
        ("GET /content/{vocabularyName}/versions/{version}", "GET", "/content/%s/versions/1" % actual, {}, True),
        ("POST /vocabularies/searches", "POST", "/vocabularies/searches", {"json_body": {"items": [{"name": actual}]}}, True),
        ("GET /external-vocabularies", "GET", "/external-vocabularies", {}, True),
        ("POST /external-vocabularies", "POST", "/external-vocabularies", {"files": ext_files}, False),
        ("GET /external-vocabularies/{name}", "GET", "/external-vocabularies/%s" % ext, {}, True),
        ("DELETE /external-vocabularies/{name}", "DELETE", "/external-vocabularies/%s" % ext, {}, False),
        ("GET /external-vocabularies/{name}/content", "GET", "/external-vocabularies/%s/content" % ext, {}, True),
        ("POST /external-vocabulary/searches", "POST", "/external-vocabulary/searches", {"json_body": {"namespaceUri": ns}}, True),
        ("POST /external-vocabularies/content", "POST", "/external-vocabularies/content", {"json_body": {"namespaceUri": ns}}, True),
    ]


def _run_matrix(context, auth, reads_only=None):
    responses = []
    for name, method, path, kwargs, is_read in _matrix_operations(context):
        if reads_only is True and not is_read:
            continue
        if reads_only is False and is_read:
            continue
        resp = request(context, method, path, auth=auth, **kwargs)
        responses.append((name, resp))
    context.matrix_responses = responses


@step(r'every secured operation is requested without a token')
def when_matrix_no_token(context):
    _run_matrix(context, False)


@step(r'every secured operation is requested by a user without a role')
def when_matrix_norole(context):
    _run_matrix(context, "norole")


@step(r'every secured read operation is requested by a viewer')
def when_matrix_viewer_reads(context):
    _run_matrix(context, "viewer", reads_only=True)


@step(r'every secured write operation is requested by a viewer')
def when_matrix_viewer_writes(context):
    _run_matrix(context, "viewer", reads_only=False)


@step(r'every operation response is a (?P<status>401|403) (?P<ptype>unauthorized|forbidden) problem')
def then_matrix_problem(context, status, ptype):
    expected_status = int(status)
    expected_type = "urn:problem-type:simpl:%s" % ptype
    expected_title = "Unauthorized" if expected_status == 401 else "Forbidden"
    for name, resp in context.matrix_responses:
        assert resp.status_code == expected_status, "%s: expected %s, got %s: %s" % (
            name, expected_status, resp.status_code, resp.text[:200])
        ctype = resp.headers.get("Content-Type", "")
        assert ctype.split(";")[0].strip().lower() == "application/problem+json", "%s: %s" % (name, ctype)
        body = resp.json()
        assert body.get("type") == expected_type, "%s: %r" % (name, body)
        assert body.get("title") == expected_title, "%s: %r" % (name, body)


@step(r'every operation response is 200')
def then_matrix_200(context):
    for name, resp in context.matrix_responses:
        assert resp.status_code == 200, "%s: expected 200, got %s: %s" % (
            name, resp.status_code, resp.text[:200])


@step(r'I send a multipart POST to "/vocabularies" with a valid file and a total body of 6291456 bytes')
def when_multipart_exact_6mb(context):
    boundary = "----vocabtest%s" % uuid.uuid4().hex
    name = map_name(context, "ExactSixMb")
    chunks = []
    def part(field, value, filename=None, ctype=None):
        disp = 'Content-Disposition: form-data; name="%s"' % field
        if filename:
            disp += '; filename="%s"' % filename
        head = "--%s\r\n%s\r\n" % (boundary, disp)
        if ctype:
            head += "Content-Type: %s\r\n" % ctype
        head += "\r\n"
        return head.encode("utf-8") + value + b"\r\n"
    chunks.append(part("name", name.encode()))
    chunks.append(part("description", b"Exact six MB body"))
    chunks.append(part("changelog", b"Initial version."))
    chunks.append(part("vocabularyFile", valid_turtle_bytes(), "vocab.ttl", "text/turtle"))
    closing = ("--%s--\r\n" % boundary).encode("utf-8")
    used = sum(len(c) for c in chunks) + len(closing)
    extra_head = part("unknownField", b"")
    # pad unknownField value so the whole HTTP body is exactly 6 MB
    need = 6291456 - used
    assert need > len(extra_head), "Cannot fit padding into exact 6 MB body"
    pad_len = need - len(extra_head)
    chunks.append(part("unknownField", b"x" * pad_len))
    body = b"".join(chunks) + closing
    assert len(body) == 6291456, len(body)
    request(
        context,
        "POST",
        "/vocabularies",
        headers={"Content-Type": "multipart/form-data; boundary=%s" % boundary},
        content=body,
    )


@step(r'a vocabulary with raw name "(?P<raw>[^"]+)" exists')
def given_raw_vocab(context, raw):
    name = resolve_text(context, raw)
    files = [
        ("name", (None, name)),
        ("description", (None, "Raw name vocabulary " + name)),
        ("changelog", (None, "Initial version.")),
        ("vocabularyFile", ("vocab.ttl", valid_turtle_bytes(), "text/turtle")),
    ]
    resp = request(context, "POST", "/vocabularies", files=files)
    if resp.status_code != 201:
        raise AssertionError("Raw vocabulary setup failed: %s %s" % (resp.status_code, resp.text))
    record_upload(context, "/vocabularies", files)


@step(r'the response has no issue in "(?P<where>[^"]+)" named "(?P<name>[^"]+)"')
def then_no_issue_named(context, where, name):
    body = context.problem if context.problem is not None else json_body_of(context.resp)
    expected_name = resolve_text(context, name)
    issues = (body or {}).get("issues") or []
    assert not any(i.get("in") == where and i.get("name") == expected_name for i in issues), (
        "Unexpected issue in %s named %s: %r" % (where, expected_name, issues)
    )


@step(r'I read the healthy API vocabulary list with name filter "(?P<value>[^"]+)"')
def when_read_healthy_list(context, value):
    actual = resolve_text(context, value)
    base = env("API_URL", "http://localhost:8196/v1").rstrip("/")
    token = auth_token(context, "admin")
    resp = requests.get(
        base + "/vocabularies?name=%s" % urllib.parse.quote(actual, safe=""),
        headers={"Authorization": "Bearer " + token},
        timeout=30,
    )
    assert resp.status_code == 200, "Healthy API list failed: %s %s" % (resp.status_code, resp.text)
    context.healthy_list = resp.json()


@step(r'the healthy API list does not contain vocabulary "(?P<logical>[^"]+)"')
def then_healthy_list_missing(context, logical):
    actual = map_name(context, logical)
    items = (context.healthy_list or {}).get("items") or []
    assert not any(i.get("name") == actual for i in items), "Healthy store unexpectedly has %s" % actual
