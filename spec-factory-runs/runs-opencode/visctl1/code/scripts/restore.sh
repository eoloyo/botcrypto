#!/usr/bin/env bash
# Restore of the vocabulary store from a backup of scripts/backup.sh (Q3, D89).
# Usage: scripts/restore.sh <backup.tar.gz> [--force]
# The backup is loaded into a staging copy first and its triple count is checked.
# The live store is only replaced when the backup is not emptier than the live store,
# so a restore never leaves the store emptier than before (D89). --force overrides
# that check. Later writes are never lost against an older backup without --force.
set -euo pipefail
cd "$(dirname "$0")/.."
set -a; . ./.env; set +a

BACKUP="${1:?usage: restore.sh <backup.tar.gz> [--force]}"
FORCE="${2:-}"
IMAGE="secoresearch/fuseki@sha256:7bc1b2a10e2e4dd3c32519964dc514b8e3f0b98840c7e38d3891abaaab7c696e"
PROJECT=$(docker compose config 2>/dev/null | grep -m1 '^name:' | awk '{print $2}')
NETWORK="${PROJECT}_internal"
STAGING="${PROJECT}_restore-staging"
CHECK="${PROJECT}-restore-check"

count_triples() { # $1 = host, $2 = auth header or empty
  local host="$1" auth="$2"
  if [ -n "$auth" ]; then
    docker compose exec -T backend wget -q -O- --header="Authorization: Basic $auth" \
      "http://$host:3030/vocabulary/sparql?query=SELECT%20(COUNT(*)%20AS%20%3Fc)%20WHERE%20%7B%20%3Fs%20%3Fp%20%3Fo%20%7D"
  else
    docker compose exec -T backend wget -q -O- \
      "http://$host:3030/vocabulary/sparql?query=SELECT%20(COUNT(*)%20AS%20%3Fc)%20WHERE%20%7B%20%3Fs%20%3Fp%20%3Fo%20%7D"
  fi | tr -d '\r\n' | grep -o '"value": "[0-9]*"' | grep -o '[0-9]*'
}

cleanup() {
  docker rm -f "$CHECK" >/dev/null 2>&1 || true
  docker volume rm "$STAGING" >/dev/null 2>&1 || true
}
trap cleanup EXIT
cleanup

echo "loading the backup into a staging copy"
docker volume create "$STAGING" >/dev/null
docker run --rm --user root -v "$STAGING":/data -v "$PWD/$(dirname "$BACKUP")":/backup:ro "$IMAGE" \
  bash -c "tar xzf /backup/$(basename "$BACKUP") -C /data"
docker run -d --name "$CHECK" --network "$NETWORK" \
  -v "$STAGING":/fuseki-base/databases \
  -v "$PWD/fuseki/assembler.ttl":/fuseki-base/configuration/assembler.ttl:ro \
  "$IMAGE" >/dev/null
# wait for the staging store
for i in $(seq 1 30); do
  if docker compose exec -T backend wget -q -O /dev/null "http://$CHECK:3030/\$/ping" 2>/dev/null; then break; fi
  sleep 1
done
BACKUP_COUNT=$(count_triples "$CHECK" "")
echo "backup holds $BACKUP_COUNT triples"

AUTH=$(printf '%s:%s' "$STORE_READ_USER" "$STORE_READ_PASSWORD" | base64 -w0)
LIVE_COUNT=$(count_triples "fuseki" "$AUTH")
echo "live store holds $LIVE_COUNT triples"

if [ "$FORCE" != "--force" ] && [ "$BACKUP_COUNT" -lt "$LIVE_COUNT" ]; then
  echo "refusing to restore: the backup is emptier than the live store (D89). Use --force to override." >&2
  exit 1
fi

echo "replacing the live store"
docker compose stop backend fuseki >/dev/null
VOLUME=$(docker volume ls -q --filter "label=com.docker.compose.project=$PROJECT" --filter "name=fuseki-data" | head -1)
docker run --rm --user root -v "$VOLUME":/data -v "$PWD/$(dirname "$BACKUP")":/backup:ro "$IMAGE" \
  bash -c "rm -rf /data/* && tar xzf /backup/$(basename "$BACKUP") -C /data"
docker compose start fuseki backend >/dev/null
echo "waiting for the store to come back"
for i in $(seq 1 60); do
  if docker compose exec -T backend wget -q -O /dev/null --header="Authorization: Basic $AUTH" \
      "http://fuseki:3030/vocabulary/sparql?query=ASK%20%7B%20%3Fs%20%3Fp%20%3Fo%20%7D" 2>/dev/null; then break; fi
  sleep 1
done
RESTORED_COUNT=$(count_triples "fuseki" "$AUTH")
echo "restored store holds $RESTORED_COUNT triples (backup had $BACKUP_COUNT)"
if [ "$RESTORED_COUNT" != "$BACKUP_COUNT" ]; then
  echo "restored count does not match the backup count" >&2
  exit 1
fi
echo "restore complete"
