#!/usr/bin/env bash
# One entry point for the stack of the Vocabulary Manager (build profile run 14,
# compose project vm-factory-run14-msds1). The start command of the build profile is
# "bash stack.sh up"; it creates the local secrets (D131), builds the backend jar and
# the UI bundle on the host, and starts the stack with health checks so it returns
# when the system is usable.
set -euo pipefail
cd "$(dirname "$0")"

PROJECT="vm-factory-run14-msds1"
KEYCLOAK_URL="${KEYCLOAK_URL:-http://localhost:8193}"

log() { printf '%s\n' "$*" >&2; }

random_secret() {
  # 24 random hex characters; no external tools needed.
  od -An -N12 -tx1 /dev/urandom | tr -d ' \n'
}

create_secrets() {
  if [ ! -f .env ]; then
    log "Creating local secrets in .env (D131). The .env file is never committed."
    {
      echo "STORE_READ_PASSWORD=$(random_secret)"
      echo "STORE_UPDATE_PASSWORD=$(random_secret)"
      echo "STORE_ADMIN_PASSWORD=$(random_secret)"
      echo "KC_ADMIN_PASSWORD=$(random_secret)"
    } > .env
    chmod 600 .env
  fi
  # shellcheck disable=SC1091
  set -a; . ./.env; set +a
  mkdir -p .run
  sed -e "s/__STORE_READ_PASSWORD__/${STORE_READ_PASSWORD}/g" \
      -e "s/__STORE_UPDATE_PASSWORD__/${STORE_UPDATE_PASSWORD}/g" \
      -e "s/__STORE_ADMIN_PASSWORD__/${STORE_ADMIN_PASSWORD}/g" \
      fuseki/shiro.ini.template > .run/shiro.ini
  # The Fuseki container runs as uid 9008 with gid 0 (root group): group-readable.
  chmod 640 .run/shiro.ini
  # The UI nginx configuration carries the identity provider URL of the run (D123, E4).
  sed -e "s|__KEYCLOAK_URL__|${KEYCLOAK_URL}|g" \
      ui/nginx.conf.template > ui/nginx.conf
  mkdir -p ui/dist
  cat > ui/dist/config.json <<EOF
{"keycloakUrl": "${KEYCLOAK_URL}", "realm": "simpl", "clientId": "vocabulary-manager-ui"}
EOF
}

build_backend() {
  log "Building the backend jar on the host (mvn package, tests skipped here)."
  (cd backend && mvn -q -DskipTests package)
}

build_ui() {
  if [ -f ui/package.json ]; then
    log "Building the UI bundle on the host (npm)."
    (cd ui && npm ci --no-audit --no-fund --loglevel=error && npm run build)
  fi
}

cmd="${1:-}"
case "$cmd" in
  up)
    create_secrets
    running="$(docker compose -p "$PROJECT" ps --status running --format '{{.Service}}' 2>/dev/null | sort -u || true)"
    if printf '%s' "$running" | grep -qx proxy \
       && printf '%s' "$running" | grep -qx ui \
       && printf '%s' "$running" | grep -qx backend; then
      log "The stack is already running; nothing to do."
      exit 0
    fi
    build_backend
    build_ui
    docker compose -p "$PROJECT" up -d --build --wait
    log "The stack is up: API http://localhost:8196/v1, UI http://localhost:4433, Keycloak http://localhost:8193."
    ;;
  down)
    docker compose -p "$PROJECT" --profile store-down down
    ;;
  images)
    # Every image of the stack, one per line, the UI image too.
    docker compose -p "$PROJECT" --profile store-down config --images | sort -u
    ;;
  store-down-up)
    create_secrets
    build_backend
    docker compose -p "$PROJECT" --profile store-down up -d --build --wait backend-store-down
    log "The store-down backend is up on http://localhost:8199/v1 (its store is unreachable)."
    ;;
  store-down-down)
    docker compose -p "$PROJECT" --profile store-down rm -sf backend-store-down
    ;;
  *)
    echo "Usage: $0 {up|down|images|store-down-up|store-down-down}" >&2
    exit 2
    ;;
esac
