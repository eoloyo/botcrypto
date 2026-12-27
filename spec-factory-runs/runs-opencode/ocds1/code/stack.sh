#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT"

ENV_FILE="$ROOT/.env"
SHIRO_TPL="$ROOT/config/fuseki/shiro.ini.tpl"
SHIRO_FILE="$ROOT/config/fuseki/shiro.ini"

log() { printf '[stack] %s\n' "$*" >&2; }

secret() {
  python3 -c 'import secrets,string; print("".join(secrets.choice(string.ascii_letters+string.digits) for _ in range(32)))'
}

ensure_env() {
  umask 077
  touch "$ENV_FILE"
  chmod 600 "$ENV_FILE"
  local key
  for key in FUSEKI_READ_PASSWORD FUSEKI_UPDATE_PASSWORD FUSEKI_ADMIN_PASSWORD KEYCLOAK_ADMIN_PASSWORD; do
    if ! grep -q "^${key}=" "$ENV_FILE"; then
      printf '%s=%s\n' "$key" "$(secret)" >> "$ENV_FILE"
    fi
  done
  if ! grep -q '^FUSEKI_ADMIN_USER=' "$ENV_FILE"; then
    printf 'FUSEKI_ADMIN_USER=storeadmin\n' >> "$ENV_FILE"
  fi
  chmod 600 "$ENV_FILE"
}

load_env() {
  set -a
  # shellcheck disable=SC1090
  . "$ENV_FILE"
  set +a
}

render_fuseki_shiro() {
  python3 - "$SHIRO_TPL" "$SHIRO_FILE" "$FUSEKI_READ_PASSWORD" "$FUSEKI_UPDATE_PASSWORD" "$FUSEKI_ADMIN_USER" "$FUSEKI_ADMIN_PASSWORD" <<'PY'
import sys
tpl, out, read_pw, update_pw, admin_user, admin_pw = sys.argv[1:]
text = open(tpl, encoding='utf-8').read()
for old, new in (
    ('__FUSEKI_READ_PASSWORD__', read_pw),
    ('__FUSEKI_UPDATE_PASSWORD__', update_pw),
    ('__FUSEKI_ADMIN_USER__', admin_user),
    ('__FUSEKI_ADMIN_PASSWORD__', admin_pw),
):
    text = text.replace(old, new)
open(out, 'w', encoding='utf-8').write(text)
PY
  chmod 644 "$SHIRO_FILE"
}

backend_needs_build() {
  local jar="$ROOT/backend/target/vocabulary-manager.jar"
  [ ! -f "$jar" ] && return 0
  [ -n "$(find "$ROOT/backend/src" "$ROOT/backend/pom.xml" -newer "$jar" -print -quit 2>/dev/null)" ]
}

build_backend() {
  if backend_needs_build; then
    log "Building backend jar on host"
    (cd "$ROOT/backend" && mvn -q -DskipTests package)
  fi
}

ui_needs_build() {
  local dist="$ROOT/ui/dist/index.html"
  [ ! -f "$dist" ] && return 0
  [ -n "$(find "$ROOT/ui/src" "$ROOT/ui/index.html" "$ROOT/ui/package.json" "$ROOT/ui/package-lock.json" "$ROOT/ui/vite.config.ts" -newer "$dist" -print -quit 2>/dev/null)" ]
}

build_ui() {
  if [ ! -f "$ROOT/ui/package.json" ]; then
    return 0
  fi
  if [ ! -d "$ROOT/ui/node_modules" ]; then
    log "Installing UI dependencies on host"
    (cd "$ROOT/ui" && npm ci --no-audit --no-fund)
  fi
  if ui_needs_build; then
    log "Building UI bundle on host"
    (cd "$ROOT/ui" && npm run build)
    chmod -R a+rX "$ROOT/ui/dist"
  fi
}

wait_http() {
  local url="$1" timeout="${2:-180}" elapsed=0
  log "Waiting for $url"
  until curl --noproxy '*' -fsS --max-time 5 "$url" >/dev/null 2>&1; do
    if [ "$elapsed" -ge "$timeout" ]; then
      log "Timed out waiting for $url"
      return 1
    fi
    sleep 2
    elapsed=$((elapsed + 2))
  done
}

wait_keycloak() {
  local port="${KEYCLOAK_PORT:-18193}" timeout="${1:-240}" elapsed=0
  log "Waiting for Keycloak on 127.0.0.1:$port"
  until curl --noproxy '*' -fsS --max-time 5 "http://127.0.0.1:$port/realms/simpl/.well-known/openid-configuration" >/dev/null 2>&1; do
    if [ "$elapsed" -ge "$timeout" ]; then
      log "Timed out waiting for Keycloak"
      return 1
    fi
    sleep 2
    elapsed=$((elapsed + 2))
  done
}

wait_container_healthy() {
  local service="$1" timeout="${2:-180}" elapsed=0 cid status
  log "Waiting for container health: $service"
  while :; do
    cid="$(docker compose ps -q "$service" 2>/dev/null || true)"
    if [ -n "$cid" ]; then
      status="$(docker inspect --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' "$cid" 2>/dev/null || true)"
      if [ "$status" = "healthy" ] || [ "$status" = "running" ]; then
        return 0
      fi
    fi
    if [ "$elapsed" -ge "$timeout" ]; then
      log "Timed out waiting for $service"
      docker compose ps >&2 || true
      return 1
    fi
    sleep 2
    elapsed=$((elapsed + 2))
  done
}

prepare() {
  ensure_env
  load_env
  render_fuseki_shiro
  build_backend
}

cmd="${1:-up}"
case "$cmd" in
  up)
    prepare
    build_ui
    if [ -f "$ROOT/ui/Dockerfile" ]; then
      docker compose build backend backend-store-down ui
      docker compose up -d --remove-orphans
    else
      docker compose build backend backend-store-down
      docker compose up -d --remove-orphans --scale ui=0
    fi
    wait_keycloak
    wait_http "http://127.0.0.1:${API_PORT:-18196}/v1/health" 240
    wait_container_healthy backend-store-down 120
    if [ -f "$ROOT/ui/Dockerfile" ]; then
      wait_container_healthy ui 120
    fi
    log "Stack is up"
    ;;
  store-down-up)
    prepare
    docker compose build backend backend-store-down
    docker compose up -d keycloak backend-store-down
    wait_keycloak
    wait_container_healthy backend-store-down 120
    log "Store-down backend is up"
    ;;
  store-down-down)
    docker compose rm -sf backend-store-down
    ;;
  down)
    docker compose down --remove-orphans
    ;;
  status)
    docker compose ps
    ;;
  logs)
    shift || true
    docker compose logs "$@"
    ;;
  *)
    printf 'Usage: bash stack.sh {up|down|store-down-up|store-down-down|status|logs}\n' >&2
    exit 2
    ;;
esac
