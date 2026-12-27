#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
PROJECT="vm-factory-run14-ocmi1"
export PATH="/opt/node22/bin:/opt/maven/bin:$PATH"

compose() {
  docker compose -p "$PROJECT" -f "$ROOT/compose.yaml" "$@"
}

secrets() {
  local previous_umask
  previous_umask="$(umask)"
  umask 077
  mkdir -p "$ROOT/.run"
  chmod 755 "$ROOT/.run"
  if [[ ! -f "$ROOT/.env" ]]; then
    umask 077
    python3 - "$ROOT/.env" <<'PY'
import secrets
import sys
values = {
    "STORE_READ_PASSWORD": secrets.token_hex(24),
    "STORE_UPDATE_PASSWORD": secrets.token_hex(24),
    "STORE_ADMIN_PASSWORD": secrets.token_hex(24),
    "KEYCLOAK_ADMIN_PASSWORD": secrets.token_hex(24),
}
with open(sys.argv[1], "w", encoding="utf-8") as target:
    for key, value in values.items():
        target.write(f"{key}={value}\n")
PY
  fi
  python3 - "$ROOT" <<'PY'
from pathlib import Path
import sys
root = Path(sys.argv[1])
values = {}
for line in (root / ".env").read_text(encoding="utf-8").splitlines():
    if line and not line.startswith("#") and "=" in line:
        key, value = line.split("=", 1)
        values[key] = value
shiro = (root / "docker/fuseki-shiro.ini").read_text(encoding="utf-8")
for key in ("STORE_ADMIN_PASSWORD", "STORE_READ_PASSWORD", "STORE_UPDATE_PASSWORD"):
    shiro = shiro.replace("${" + key + "}", values[key])
(root / ".run/fuseki-shiro.ini").write_text(shiro, encoding="utf-8")
nginx = (root / "docker/nginx.conf.template").read_text(encoding="utf-8")
nginx = nginx.replace("__KEYCLOAK_PUBLIC_URL__", values.get("KEYCLOAK_PUBLIC_URL", "http://localhost:8193"))
(root / ".run/nginx.conf").write_text(nginx, encoding="utf-8")
PY
  chown 9008:0 "$ROOT/.run/fuseki-shiro.ini"
  chmod 600 "$ROOT/.env"
  chmod 640 "$ROOT/.run/fuseki-shiro.ini"
  chmod 644 "$ROOT/.run/nginx.conf"
  umask "$previous_umask"
}


build() {
  mvn -q -f "$ROOT/backend/pom.xml" -DskipTests -Dspotless.check.skip=true package
  npm --prefix "$ROOT/ui" ci --no-audit --no-fund
  npm --prefix "$ROOT/ui" run build
}

wait_ready() {
  local attempt token_response token health
  for attempt in $(seq 1 90); do
    token_response="$(curl -fsS -X POST 'http://localhost:8193/realms/simpl/protocol/openid-connect/token' \
      -H 'Content-Type: application/x-www-form-urlencoded' \
      --data-urlencode 'grant_type=password' \
      --data-urlencode 'client_id=vocabulary-tests' \
      --data-urlencode 'username=ga-admin' \
      --data-urlencode 'password=Password1!' 2>/dev/null || true)"
    token="$(python3 -c 'import json,sys; print(json.load(sys.stdin).get("access_token", ""))' <<<"$token_response" 2>/dev/null || true)"
    if [[ -n "$token" ]]; then
      health="$(curl -fsS -H "Authorization: Bearer $token" 'http://localhost:8196/v1/health' 2>/dev/null || true)"
      if python3 -c 'import json,sys; raise SystemExit(0 if json.load(sys.stdin).get("status") == "UP" else 1)' <<<"$health" 2>/dev/null && \
          curl -fsS 'http://localhost:4433/' >/dev/null 2>&1; then
        return 0
      fi
    fi
    sleep 2
  done
  compose logs --no-color --tail=80 || true
  return 1
}

up() {
  local -a running_backends
  mapfile -t running_backends < <(compose ps -q backend 2>/dev/null || true)
  if [[ -n "$(compose ps -q proxy 2>/dev/null || true)" && ${#running_backends[@]} -ge 2 ]]; then
    wait_ready
    return 0
  fi
  secrets
  build
  compose run --rm --no-deps --user 0 --entrypoint sh store -c 'chown -R 9008:0 /fuseki-base/databases'
  compose up -d --build --wait --scale backend=2
  wait_ready
}

down() {
  compose --profile store-down down --remove-orphans
}

images() {
  secrets
  compose --profile store-down config --images | sort -u
}

store_down_up() {
  if [[ -z "$(compose ps -q proxy 2>/dev/null || true)" ]]; then
    up
  else
    secrets
  fi
  compose --profile store-down up -d --build --wait backend-store-down
  local attempt code
  for attempt in $(seq 1 60); do
    code="$(curl -sS -o /dev/null -w '%{http_code}' 'http://localhost:8199/v1/vocabularies' 2>/dev/null || true)"
    [[ "$code" == "401" ]] && return 0
    sleep 1
  done
  return 1
}

store_down_down() {
  compose --profile store-down stop backend-store-down 2>/dev/null || true
  compose --profile store-down rm -f backend-store-down 2>/dev/null || true
}

case "${1:-}" in
  up) up ;;
  down) down ;;
  images) images ;;
  store-down-up) store_down_up ;;
  store-down-down) store_down_down ;;
  *) printf 'Usage: %s {up|down|images|store-down-up|store-down-down}\n' "$0" >&2; exit 2 ;;
esac
