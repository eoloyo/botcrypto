import base64
import json
import os
import time
from pathlib import Path

import requests


UNSET = object()


def jwt_claims(token):
    part = token.split(".")[1]
    part += "=" * (-len(part) % 4)
    return json.loads(base64.urlsafe_b64decode(part))


class ApiClient:
    def __init__(self):
        self.base_url = os.environ.get("API_URL", "http://127.0.0.1:8196/v1").rstrip("/")
        self.token_url = os.environ.get("TOKEN_URL", "http://127.0.0.1:8193/realms/simpl/protocol/openid-connect/token")
        self.other_token_url = os.environ.get("TOKEN_URL_OTHER", "http://127.0.0.1:8193/realms/simpl-other/protocol/openid-connect/token")
        self.content_base = os.environ.get("VOCABULARY_CONTENT_BASE_URL", "https://authority.example/vocabulary-manager").rstrip("/")
        self.password = os.environ.get("TEST_PASSWORD", "Password1!")
        self.users = {
            "ga-admin": os.environ.get("ADMIN_USERNAME", "ga-admin"),
            "ga-viewer": os.environ.get("VIEWER_USERNAME", "ga-viewer"),
            "ga-norole": os.environ.get("NOROLE_USERNAME", "ga-norole"),
        }
        self.clients = {
            "default": os.environ.get("TOKEN_CLIENT", "vocabulary-tests"),
            "noaud": os.environ.get("TOKEN_CLIENT_NOAUD", "vocabulary-tests-noaud"),
            "short": os.environ.get("TOKEN_CLIENT_SHORT", "vocabulary-tests-short"),
        }
        self.tokens = {}
        self.http = requests.Session()

    def get_token(self, user="ga-admin", client="default", other_issuer=False, force=False):
        username = self.users.get(user, user)
        client_id = self.clients.get(client, client)
        token_url = self.other_token_url if other_issuer else self.token_url
        key = (token_url, client_id, username)
        cached = self.tokens.get(key)
        if not force and cached and time.time() + 5 < cached[1]:
            return cached[0]
        response = self.http.post(
            token_url,
            data={
                "grant_type": "password",
                "client_id": client_id,
                "username": username,
                "password": self.password,
                "scope": "openid",
            },
            headers={"Accept": "application/json"},
            timeout=20,
        )
        assert response.status_code == 200, f"Token request failed: {response.status_code} {response.text[:500]}"
        token = response.json()["access_token"]
        expiry = float(jwt_claims(token).get("exp", time.time() + 300))
        self.tokens[key] = (token, expiry)
        return token

    def url(self, path):
        if path.startswith("http://") or path.startswith("https://"):
            return path
        return self.base_url + "/" + path.lstrip("/")

    def request(self, method, path, user=None, token=None, headers=None, json_body=UNSET,
                data=None, files=None, raw=UNSET, content_type=None, timeout=70):
        request_headers = {"Accept": "*/*"}
        if headers:
            request_headers.update(headers)
        if token:
            request_headers["Authorization"] = f"Bearer {token}"
        elif user:
            request_headers["Authorization"] = f"Bearer {self.get_token(user)}"
        kwargs = {"headers": request_headers, "timeout": timeout}
        if json_body is not UNSET:
            kwargs["json"] = json_body
        if data is not None or files is not None:
            kwargs["data"] = data or []
            kwargs["files"] = files or []
        if raw is not UNSET:
            kwargs["data"] = raw
            if content_type:
                request_headers["Content-Type"] = content_type
        started = time.monotonic()
        response = self.http.request(method, self.url(path), **kwargs)
        response.elapsed_seconds = time.monotonic() - started
        return response


def response_json(response):
    assert response.content, f"Expected a JSON body, got empty body with status {response.status_code}"
    try:
        return response.json()
    except ValueError as error:
        raise AssertionError(f"Expected JSON, got {response.text[:500]}") from error


def field(body, path):
    value = body
    for part in path.split("."):
        if isinstance(value, list):
            value = value[int(part)]
        else:
            value = value[part]
    return value


def valid_turtle(run_id, namespace=None):
    namespace = namespace or f"http://example.org/{run_id}/"
    return (
        f"@prefix ex: <{namespace}> .\n"
        "@prefix skos: <http://www.w3.org/2004/02/skos/core#> .\n"
        "ex:Scheme a skos:ConceptScheme ;\n"
        "  skos:prefLabel \"Example vocabulary\"@en .\n"
    ).encode()


def padded_turtle(content, size):
    if len(content) > size:
        raise ValueError("Content is already larger than requested size")
    remaining = size - len(content)
    if remaining == 0:
        return content
    if remaining < 3:
        return content + b" " * remaining
    return content + b"\n#" + b"x" * (remaining - 3) + b"\n"


def work_path(relative):
    return Path(__file__).resolve().parents[2] / relative
