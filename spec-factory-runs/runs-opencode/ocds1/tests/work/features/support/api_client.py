import base64
import json
import os
import threading
import time

import requests


class ApiClient:
    _tokens = {}
    _token_lock = threading.Lock()

    def __init__(self, base_url, token_url, timeout):
        self.base_url = base_url.rstrip("/")
        self.token_url = token_url
        self.timeout = timeout
        self.session = requests.Session()

    @classmethod
    def from_env(cls):
        return cls(
            os.getenv("API_URL", "http://127.0.0.1:18196/v1"),
            os.getenv("TOKEN_URL", "http://127.0.0.1:18193/realms/simpl/protocol/openid-connect/token"),
            float(os.getenv("API_TIMEOUT", "90")),
        )

    def close(self):
        self.session.close()

    def url(self, path):
        return self.base_url + "/" + path.lstrip("/")

    def token(self, user="ga-admin", client_id=None, token_url=None):
        client_id = client_id or os.getenv("TOKEN_CLIENT", "vocabulary-tests")
        token_url = token_url or self.token_url
        key = (token_url, client_id, user)
        with self._token_lock:
            cached = self._tokens.get(key)
            if cached and cached["expires_at"] - time.time() > 20:
                return cached["token"], cached["expires_at"]
            usernames = {
                "ga-admin": os.getenv("GA_ADMIN_USERNAME", "ga-admin"),
                "ga-viewer": os.getenv("GA_VIEWER_USERNAME", "ga-viewer"),
                "ga-norole": os.getenv("GA_NOROLE_USERNAME", "ga-norole"),
            }
            passwords = {
                "ga-admin": os.getenv("GA_ADMIN_PASSWORD", "Password1!"),
                "ga-viewer": os.getenv("GA_VIEWER_PASSWORD", "Password1!"),
                "ga-norole": os.getenv("GA_NOROLE_PASSWORD", "Password1!"),
            }
            response = requests.post(
                token_url,
                data={
                    "grant_type": "password",
                    "client_id": client_id,
                    "scope": "openid",
                    "username": usernames.get(user, user),
                    "password": passwords.get(user, "Password1!"),
                },
                timeout=self.timeout,
            )
            response.raise_for_status()
            body = response.json()
            token = body["access_token"]
            expires_at = time.time() + float(body.get("expires_in", 300))
            try:
                payload = token.split(".")[1]
                payload += "=" * (-len(payload) % 4)
                claims = json.loads(base64.urlsafe_b64decode(payload))
                expires_at = float(claims.get("exp", expires_at))
            except Exception:
                pass
            self._tokens[key] = {"token": token, "expires_at": expires_at}
            return token, expires_at

    def request(self, method, path, user="ga-admin", token_override=None, **kwargs):
        headers = dict(kwargs.pop("headers", {}) or {})
        if user == "invalid":
            headers["Authorization"] = "Bearer definitely-not-a-valid-token"
        elif user != "none":
            token = token_override or self.token(user)[0]
            headers["Authorization"] = "Bearer " + token
        kwargs.setdefault("timeout", self.timeout)
        response = self.session.request(method.upper(), self.url(path), headers=headers, **kwargs)
        return response
