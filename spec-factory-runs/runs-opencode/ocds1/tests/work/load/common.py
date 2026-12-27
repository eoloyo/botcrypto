import base64
import json
import os
import threading
import time
import uuid
from pathlib import Path

import requests


WORK = Path(__file__).resolve().parents[1]
REPORTS = WORK / "reports"
METADATA = Path(os.getenv("LOAD_METADATA", str(REPORTS / "load-seed.json")))
API_URL = os.getenv("API_URL", "http://127.0.0.1:18196/v1").rstrip("/")
TOKEN_URL = os.getenv("TOKEN_URL", "http://127.0.0.1:18193/realms/simpl/protocol/openid-connect/token")


def api_url(path):
    return API_URL + "/" + path.lstrip("/")


def env_int(name, default):
    return int(os.getenv(name, str(default)))


def turtle_bytes(namespace, size, marker):
    base = (
        "@prefix ex: <" + namespace + "> .\n"
        "@prefix skos: <http://www.w3.org/2004/02/skos/core#> .\n"
        "ex:Concept a skos:Concept ;\n"
        "  skos:prefLabel \"" + marker + "\"@en .\n"
    ).encode()
    if size < len(base) + 3:
        raise ValueError("Turtle size is too small")
    return base + b"# " + b"x" * (size - len(base) - 3) + b"\n"


class TokenProvider:
    def __init__(self):
        self.tokens = {}
        self.lock = threading.Lock()
        self.session = requests.Session()

    def token(self, user="ga-admin"):
        with self.lock:
            cached = self.tokens.get(user)
            if cached and cached[1] - time.time() > 30:
                return cached[0]
            usernames = {
                "ga-admin": os.getenv("GA_ADMIN_USERNAME", "ga-admin"),
                "ga-viewer": os.getenv("GA_VIEWER_USERNAME", "ga-viewer"),
            }
            passwords = {
                "ga-admin": os.getenv("GA_ADMIN_PASSWORD", "Password1!"),
                "ga-viewer": os.getenv("GA_VIEWER_PASSWORD", "Password1!"),
            }
            response = self.session.post(
                TOKEN_URL,
                data={
                    "grant_type": "password",
                    "client_id": os.getenv("TOKEN_CLIENT", "vocabulary-tests"),
                    "scope": "openid",
                    "username": usernames.get(user, user),
                    "password": passwords.get(user, "Password1!"),
                },
                timeout=float(os.getenv("API_TIMEOUT", "90")),
            )
            response.raise_for_status()
            body = response.json()
            token = body["access_token"]
            expires_at = time.time() + float(body.get("expires_in", 300))
            try:
                payload = token.split(".")[1]
                payload += "=" * (-len(payload) % 4)
                claims = json.loads(base64.urlsafe_b64decode(payload))
                expires_at = float(claims["exp"])
            except Exception:
                pass
            self.tokens[user] = (token, expires_at)
            return token

    def headers(self, user="ga-admin"):
        return {
            "Authorization": "Bearer " + self.token(user),
            "X-Correlation-Id": "load-" + uuid.uuid4().hex,
        }


LOCAL = threading.local()


def direct_session():
    if not hasattr(LOCAL, "session"):
        LOCAL.session = requests.Session()
    return LOCAL.session


def direct_request(method, path, tokens, user="ga-admin", **kwargs):
    response = direct_session().request(
        method,
        api_url(path),
        headers=tokens.headers(user),
        timeout=float(os.getenv("API_TIMEOUT", "90")),
        **kwargs,
    )
    return response


def create_direct(name, namespace, size, tokens, description="Load seed", changelog="Initial version."):
    content = turtle_bytes(namespace, size, name)
    response = direct_request(
        "POST",
        "/vocabularies",
        tokens,
        data={"name": name, "description": description, "changelog": changelog},
        files={"vocabularyFile": ("vocabulary.ttl", content, "text/turtle")},
    )
    if response.status_code != 201:
        raise RuntimeError("Seed create failed for " + name + ": " + str(response.status_code) + " " + response.text[:500])
    return response.json()


def version_direct(name, namespace, size, tokens, marker):
    content = turtle_bytes(namespace, size, marker)
    response = direct_request(
        "POST",
        "/vocabularies/" + name + "/versions",
        tokens,
        data={"description": "Load seed " + marker, "changelog": "Load change " + marker},
        files={"vocabularyFile": ("vocabulary.ttl", content, "text/turtle")},
    )
    if response.status_code != 201:
        raise RuntimeError("Seed version failed for " + name + ": " + str(response.status_code) + " " + response.text[:500])
    return response.json()


def register_external_direct(name, namespace, alias, size, tokens):
    content = turtle_bytes(namespace, size, name)
    response = direct_request(
        "POST",
        "/external-vocabularies",
        tokens,
        data={
            "name": name,
            "namespaceUri": namespace,
            "aliasUris": alias,
            "sourceUri": "https://example.com/load/source.ttl",
            "description": "Load test external vocabulary",
        },
        files={"vocabularyFile": ("external.ttl", content, "text/turtle")},
    )
    if response.status_code != 201:
        raise RuntimeError("Seed external registration failed: " + str(response.status_code) + " " + response.text[:500])
    return response.json()


def load_metadata():
    if not METADATA.exists():
        raise RuntimeError("Load seed metadata is missing. Run load/seed.py first")
    metadata = json.loads(METADATA.read_text())
    if metadata.get("api_url") != API_URL:
        raise RuntimeError("Load seed metadata belongs to a different API_URL")
    return metadata
