#!/usr/bin/env bash
# The one entry point of the stack (D131). Builds on the host, then starts the compose project.
set -euo pipefail
cd "$(dirname "$0")"
export PATH="/opt/maven/bin:/opt/node22/bin:$PATH"

cmd="${1:-}"

create_env() {
  echo "creating local secrets in .env (D131)"
  local rp up kp
  rp=$(openssl rand -hex 16)
  up=$(openssl rand -hex 16)
  kp=$(openssl rand -hex 16)
  cat > .env <<ENVEOF
STORE_READ_USER=reader
STORE_READ_PASSWORD=$rp
STORE_UPDATE_USER=updater
STORE_UPDATE_PASSWORD=$up
KC_ADMIN_USER=admin
KC_ADMIN_PASSWORD=$kp
BACKEND_CPUS=2
BACKEND_MEMORY=1.5G
STORE_CPUS=2
STORE_MEMORY=2G
KEYCLOAK_CPUS=1
KEYCLOAK_MEMORY=1G
PROXY_CPUS=0.5
PROXY_MEMORY=256M
ENVEOF
  chmod 600 .env
}

render_shiro() {
  # D83: the store passwords come from the environment, rendered into the mounted shiro.ini.
  set -a; . ./.env; set +a
  sed -e "s/__STORE_READ_PASSWORD__/${STORE_READ_PASSWORD}/" \
      -e "s/__STORE_UPDATE_PASSWORD__/${STORE_UPDATE_PASSWORD}/" \
      fuseki/shiro.ini.template > fuseki/shiro.ini
  chmod 644 fuseki/shiro.ini
}

case "$cmd" in
  up)
    if docker compose ps --status running -q 2>/dev/null | grep -q .; then
      echo "stack already running"
      exit 0
    fi
    [ -f .env ] || create_env
    render_shiro
    echo "building the backend jar on the host"
    (cd backend && mvn -q -DskipTests package)
    if [ -f ui/package.json ]; then
      echo "building the UI bundle on the host"
      (cd ui && npm ci --no-audit --no-fund --loglevel=error && npm run build)
      rm -rf proxy/html
      cp -r ui/dist proxy/html
    fi
    docker compose up -d --build --wait
    ;;
  down)
    docker compose down
    ;;
  images)
    docker compose --profile store-down config --images | sort -u
    ;;
  store-down-up)
    # D44: a second backend whose store is unreachable, API on the api_store_down port.
    [ -f .env ] || create_env
    render_shiro
    (cd backend && mvn -q -DskipTests package)
    docker compose --profile store-down up -d --build --wait backend-store-down
    ;;
  store-down-down)
    docker compose --profile store-down rm -sf backend-store-down
    ;;
  *)
    echo "usage: $0 {up|down|images|store-down-up|store-down-down}" >&2
    exit 1
    ;;
esac
