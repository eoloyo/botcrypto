#!/usr/bin/env bash
# Daily backup of the whole vocabulary store (Q3, D89).
# Usage: scripts/backup.sh [backup-dir]
# The backup is a tar.gz of the TDB2 database directory plus a .count file with the
# triple count at backup time. Writes are frozen briefly (fuseki stops) so the file
# copy is consistent. Keep the backup directory outside the host in production (Q3).
set -euo pipefail
cd "$(dirname "$0")/.."
set -a; . ./.env; set +a

BACKUP_DIR="${1:-backups}"
mkdir -p "$BACKUP_DIR"
TS=$(date -u +%Y%m%dT%H%M%SZ)
OUT="$BACKUP_DIR/vocabulary-$TS.tar.gz"

VOLUME=$(docker compose ps -q fuseki | xargs -r docker inspect -f '{{range .Mounts}}{{if eq .Destination "/fuseki-base/databases"}}{{.Name}}{{end}}{{end}}')
if [ -z "$VOLUME" ]; then
  echo "fuseki is not running; start the stack first" >&2
  exit 1
fi

# Triple count before the backup, for the restore check (D89).
AUTH=$(printf '%s:%s' "$STORE_READ_USER" "$STORE_READ_PASSWORD" | base64 -w0)
COUNT=$(docker compose exec -T backend wget -q -O- --header="Authorization: Basic $AUTH" \
  "http://fuseki:3030/vocabulary/sparql?query=SELECT%20(COUNT(*)%20AS%20%3Fc)%20WHERE%20%7B%20%3Fs%20%3Fp%20%3Fo%20%7D" \
  | tr -d '\r\n' | grep -o '"value": "[0-9]*"' | grep -o '[0-9]*')
echo "$COUNT" > "$OUT.count"

echo "freezing writes and copying $VOLUME to $OUT ($COUNT triples)"
docker compose stop fuseki >/dev/null
trap 'docker compose start fuseki >/dev/null 2>&1 || true' EXIT
docker run --rm --user root -v "$VOLUME":/data:ro -v "$PWD/$BACKUP_DIR":/backup \
  secoresearch/fuseki@sha256:7bc1b2a10e2e4dd3c32519964dc514b8e3f0b98840c7e38d3891abaaab7c696e \
  tar czf "/backup/$(basename "$OUT")" -C /data .
docker compose start fuseki >/dev/null
trap - EXIT
echo "backup written: $OUT"
