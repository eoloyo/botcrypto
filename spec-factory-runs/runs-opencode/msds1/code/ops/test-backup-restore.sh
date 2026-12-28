#!/usr/bin/env bash
# Runs a backup and restore round trip on the local stack.
# It takes a backup, creates a probe vocabulary afterwards, stops the backend,
# restores the backup, starts the backend again and checks that the probe is gone.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
PROJECT="vm-factory-run14-msds1"
STORE_READ_PASSWORD="$(grep '^STORE_READ_PASSWORD=' .env | cut -d= -f2-)"
STORE_ADMIN_PASSWORD="$(grep '^STORE_ADMIN_PASSWORD=' .env | cut -d= -f2-)"

ROUND_DIR="$ROOT/runtime/backup-roundtrip"
rm -rf "$ROUND_DIR"
mkdir -p "$ROUND_DIR/export"
chmod 777 "$ROUND_DIR" "$ROUND_DIR/export"

compose() {
  docker compose -p "$PROJECT" -f compose.yaml "$@"
}

run_ops() {
  compose run --rm --no-deps --entrypoint bash \
    -v "$ROOT/ops:/ops:ro" \
    -v "$ROUND_DIR:/backup" \
    -e FUSEKI_URL=http://store:3030 \
    -e FUSEKI_READ_USER=readuser \
    -e FUSEKI_READ_PASSWORD="$STORE_READ_PASSWORD" \
    -e FUSEKI_ADMIN_USER=adminuser \
    -e FUSEKI_ADMIN_PASSWORD="$STORE_ADMIN_PASSWORD" \
    -e BACKUP_TARGET=/backup/export \
    backend "$@"
}

token="$(curl --noproxy '*' -sS -X POST http://localhost:8193/realms/simpl/protocol/openid-connect/token \
  -d grant_type=password -d client_id=vocabulary-tests -d username=ga-admin \
  -d 'password=Password1!' -d scope=openid |
  python3 -c 'import json,sys; print(json.load(sys.stdin)["access_token"])')"

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK" "$ROUND_DIR"' EXIT
cat > "$WORK/roundtrip.ttl" <<'TTL'
@prefix ex: <http://example.org/roundtrip#> .
@prefix skos: <http://www.w3.org/2004/02/skos/core#> .
ex:Scheme a skos:ConceptScheme ;
    skos:prefLabel "Round trip"@en .
TTL

NAME="RestoreProbe$(date +%s)"
echo "1. backup"
run_ops /ops/backup.sh /backup/vocabulary-backup.tar.gz | tail -2
[ -f "$ROUND_DIR/export/vocabulary-backup.tar.gz" ] || {
  echo "backup copy target did not receive the archive" >&2
  exit 1
}

echo "2. create probe vocabulary after the backup"
create_code="$(curl --noproxy '*' -sS -o "$WORK/create.json" -w '%{http_code}' \
  -X POST http://localhost:8196/v1/vocabularies \
  -H "Authorization: Bearer $token" \
  -F "name=$NAME" -F "description=Probe after backup" \
  -F "changelog=Initial version." \
  -F "vocabularyFile=@$WORK/roundtrip.ttl;type=text/turtle")"
[ "$create_code" = "201" ] || {
  echo "could not create probe vocabulary (HTTP $create_code)" >&2
  cat "$WORK/create.json" >&2
  exit 1
}

echo "3. stop backend and restore the backup"
compose stop backend >/dev/null
run_ops /ops/restore.sh /backup/vocabulary-backup.tar.gz | tail -3
compose start backend >/dev/null
for _ in $(seq 1 60); do
  code="$(curl --noproxy '*' -sS -o /dev/null -w '%{http_code}' http://localhost:8196/v1/health || true)"
  [ "$code" = "200" ] && break
  sleep 1
done
[ "${code:-}" = "200" ] || {
  echo "backend did not become healthy after restore" >&2
  exit 1
}

echo "4. check that the restore replaced the dataset"
probe_code="$(curl --noproxy '*' -sS -o /dev/null -w '%{http_code}' \
  -H "Authorization: Bearer $token" "http://localhost:8196/v1/vocabularies/$NAME")"
[ "$probe_code" = "404" ] || {
  echo "probe vocabulary still present after restore (HTTP $probe_code)" >&2
  exit 1
}

echo "5. compaction"
run_ops /ops/compact.sh | tail -2

echo "ROUND TRIP OK: backup, copy target, restore into new dataset, count check, replace, compaction"
