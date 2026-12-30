#!/usr/bin/env bash
# Shared helpers of the store scripts (backup.sh, restore.sh, compact.sh).
# The scripts run on the host and talk to the Fuseki container of the compose
# project over its internal network. They need the stack to be up (bash stack.sh up)
# because they read the store admin password from .env (D131).
set -u

SCRIPT_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
WORK_DIR=$(cd "$SCRIPT_DIR/.." && pwd)
PROJECT="${COMPOSE_PROJECT:-vm-factory-run14-msds1}"
GRAPH="http://simpl.eu/vocabulary-manager/graph/metadata"
TMP_GRAPH="http://simpl.eu/vocabulary-manager/graph/restore-tmp"
STAGING="vocabulary-restore"

die() { echo "ERROR: $*" >&2; exit 1; }

[ -f "$WORK_DIR/.env" ] || die "no .env in $WORK_DIR; run bash stack.sh up first"
set -a
. "$WORK_DIR/.env"
set +a
[ -n "${STORE_ADMIN_PASSWORD:-}" ] || die "STORE_ADMIN_PASSWORD missing in .env"

# Run a bash script inside the fuseki container. The script text comes from
# stdin. Extra environment passes as NAME=VALUE arguments before the redirect.
fuseki_run() {
  local envs=()
  local kv
  for kv in "$@"; do
    envs+=(-e "$kv")
  done
  docker compose -p "$PROJECT" exec -T "${envs[@]}" \
    -e STORE_ADMIN_PASSWORD="$STORE_ADMIN_PASSWORD" \
    -e GRAPH="$GRAPH" -e TMP_GRAPH="$TMP_GRAPH" -e STAGING="$STAGING" \
    fuseki bash -s
}

# Copy a host file into the fuseki container.
fuseki_copy_in() {
  docker compose -p "$PROJECT" cp "$1" "fuseki:$2"
}

# Copy a file out of the fuseki container to the host.
fuseki_copy_out() {
  docker compose -p "$PROJECT" cp "fuseki:$1" "$2"
}
