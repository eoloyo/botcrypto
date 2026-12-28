#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"
PROJECT="vm-factory-run14-msds1"
ENV_FILE=".env"
RUNTIME_DIR="runtime"
BACKEND_IMAGE="vm-factory-run14-msds1-backend:1.0.0"
UI_IMAGE="vm-factory-run14-msds1-ui:1.0.0"
STORE_IMAGE="vm-factory-run14-msds1-store:1.0.0"
FUSEKI_REF="secoresearch/fuseki:6.4.0@sha256:7bc1b2a10e2e4dd3c32519964dc514b8e3f0b98840c7e38d3891abaaab7c696e"
FUSEKI_LOCAL_DIGEST="secoresearch/fuseki@sha256:7bc1b2a10e2e4dd3c32519964dc514b8e3f0b98840c7e38d3891abaaab7c696e"

random_hex() {
  if command -v openssl >/dev/null 2>&1; then
    openssl rand -hex 24
  else
    head -c 24 /dev/urandom | od -An -tx1 | tr -d ' \n'
  fi
}

ensure_env() {
  if [ ! -f "$ENV_FILE" ]; then
    (
      umask 077
      cat > "$ENV_FILE" <<ENV
STORE_READ_PASSWORD=$(random_hex)
STORE_UPDATE_PASSWORD=$(random_hex)
STORE_ADMIN_PASSWORD=$(random_hex)
KEYCLOAK_ADMIN_USER=admin
KEYCLOAK_ADMIN_PASSWORD=$(random_hex)
KEYCLOAK_PUBLIC_URL=http://localhost:8193
ISSUER_URI=http://localhost:8193/realms/simpl
VOCABULARY_CONTENT_BASE_URL=https://authority.example/vocabulary-manager
BACKEND_CPUS=2
BACKEND_MEMORY=1536m
STORE_CPUS=2
STORE_MEMORY=2g
KEYCLOAK_CPUS=1
KEYCLOAK_MEMORY=1g
PROXY_CPUS=0.5
PROXY_MEMORY=256m
ENV
    )
    chmod 600 "$ENV_FILE"
  fi
  # shellcheck disable=SC1090
  set -a
  . "$ENV_FILE"
  set +a
}

ensure_runtime() {
  mkdir -p "$RUNTIME_DIR" "$RUNTIME_DIR/keycloak-data"
  chown 1000:0 "$RUNTIME_DIR/keycloak-data" 2>/dev/null || true
  chmod 750 "$RUNTIME_DIR/keycloak-data"
  python3 - "$ENV_FILE" "$RUNTIME_DIR/shiro.ini" <<'PY'
import sys
from pathlib import Path
env = {}
for line in Path(sys.argv[1]).read_text().splitlines():
    if "=" in line and not line.lstrip().startswith("#"):
        k, v = line.split("=", 1)
        env[k.strip()] = v.strip()
template = Path("fuseki/shiro.ini.template").read_text()
out = (template
       .replace("__READ_PASSWORD__", env.get("STORE_READ_PASSWORD", "readpass"))
       .replace("__UPDATE_PASSWORD__", env.get("STORE_UPDATE_PASSWORD", "updatepass"))
       .replace("__ADMIN_PASSWORD__", env.get("STORE_ADMIN_PASSWORD", "adminpass")))
Path(sys.argv[2]).write_text(out)
PY
  chmod 640 "$RUNTIME_DIR/shiro.ini"
  local kc_url="${KEYCLOAK_PUBLIC_URL:-http://localhost:8193}"
  python3 - "$kc_url" "$RUNTIME_DIR/nginx.conf" <<'PY'
import sys
from pathlib import Path
template = Path("nginx/nginx.conf.template").read_text()
Path(sys.argv[2]).write_text(template.replace("__KEYCLOAK_PUBLIC_URL__", sys.argv[1]))
PY
  cat > "$RUNTIME_DIR/app-config.json" <<JSON
{"apiBase":"/v1","keycloakUrl":"${kc_url}","realm":"simpl","clientId":"vocabulary-manager-ui","uiOrigin":"http://localhost:4433"}
JSON
  chmod 644 "$RUNTIME_DIR/nginx.conf" "$RUNTIME_DIR/app-config.json"
}

ensure_fuseki_image() {
  if docker image inspect "$FUSEKI_REF" >/dev/null 2>&1; then
    return 0
  fi
  if docker image inspect "$FUSEKI_LOCAL_DIGEST" >/dev/null 2>&1; then
    docker tag "$FUSEKI_LOCAL_DIGEST" secoresearch/fuseki:6.4.0
    return 0
  fi
  echo "Fuseki image $FUSEKI_REF is not available locally" >&2
  return 1
}

build_host_artifacts() {
  echo "Building backend jar on host..."
  (cd backend && /opt/maven/bin/mvn -q -DskipTests package)
  chmod 644 backend/target/vocabulary-manager-backend-1.0.0.jar
  echo "Building UI bundle on host..."
  (cd ui && npm install --no-audit --no-fund --silent && npm run build)
  find ui/dist -type f -exec chmod 644 {} +
  find ui/dist -type d -exec chmod 755 {} +
}

compose() {
  docker compose -p "$PROJECT" -f compose.yaml "$@"
}

stack_running() {
  local services
  services="$(compose ps --status running --services 2>/dev/null || true)"
  for s in store keycloak backend proxy; do
    if ! printf '%s\n' "$services" | grep -qx "$s"; then
      return 1
    fi
  done
  return 0
}

wait_usable() {
  echo "Waiting for the API and identity provider..."
  for _ in $(seq 1 120); do
    local api_code kc_code
    api_code="$(curl --noproxy '*' -s -o /dev/null -w '%{http_code}' http://localhost:8196/v1/health || true)"
    kc_code="$(curl --noproxy '*' -s -o /dev/null -w '%{http_code}' http://localhost:8193/realms/simpl/.well-known/openid-configuration || true)"
    if [ "$api_code" = "200" ] && [ "$kc_code" = "200" ]; then
      echo "Stack is usable."
      return 0
    fi
    sleep 1
  done
  echo "Stack did not become usable in time." >&2
  compose ps >&2 || true
  return 1
}

cmd="${1:-}"
case "$cmd" in
  up)
    ensure_env
    if stack_running; then
      if wait_usable; then
        exit 0
      fi
    fi
    ensure_runtime
    ensure_fuseki_image
    build_host_artifacts
    compose up -d --build --wait --scale backend=2
    wait_usable
    ;;
  down)
    ensure_env
    compose --profile store-down down --remove-orphans
    ;;
  images)
    printf '%s\n' "$BACKEND_IMAGE" "$UI_IMAGE" "$STORE_IMAGE" "quay.io/keycloak/keycloak:26.8.4@sha256:d6fa62cdbf02f731d58ecc23d26dc90d3696a7bd839d6452189ad19b454bb165"
    ;;
  store-down-up)
    ensure_env
    ensure_runtime
    ensure_fuseki_image
    if ! docker image inspect "$BACKEND_IMAGE" >/dev/null 2>&1; then
      build_host_artifacts
      compose build backend
    fi
    compose --profile store-down up -d --no-build --wait backend-store-down
    for _ in $(seq 1 60); do
      code="$(curl --noproxy '*' -s -o /dev/null -w '%{http_code}' http://localhost:8199/v1/health || true)"
      if [ "$code" = "503" ] || [ "$code" = "200" ]; then
        exit 0
      fi
      sleep 1
    done
    echo "store-down backend did not start in time." >&2
    exit 1
    ;;
  store-down-down)
    docker compose -p "$PROJECT" -f compose.yaml --profile store-down rm -sf backend-store-down
    ;;
  *)
    echo "Usage: $0 {up|down|images|store-down-up|store-down-down}" >&2
    exit 2
    ;;
esac
