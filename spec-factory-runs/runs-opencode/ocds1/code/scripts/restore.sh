#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
TARGET="${BACKUP_TARGET:-/var/backups/vocabulary-manager}"
BACKUP="${1:-}"
if [ -z "$BACKUP" ]; then
  BACKUP="$(ls -1t "$TARGET"/vocabulary-store-*.tar.gz 2>/dev/null | head -1 || true)"
fi
[ -n "$BACKUP" ] && [ -f "$BACKUP" ] || { echo "usage: $0 <backup.tar.gz>" >&2; exit 2; }

echo "[restore] stopping backend instances and store" >&2
docker compose stop backend backend-store-down store >/dev/null

# The store volume is mounted at /fuseki-base/databases (a mountpoint that cannot be renamed or removed).
# Swap its contents inside one helper container and roll back from an in-volume copy on failure.
docker compose run --rm -T --no-deps --entrypoint sh store -c '
  set -eu
  rm -rf /fuseki-base/restore
  mkdir -p /fuseki-base/restore
  tar -xzf - -C /fuseki-base/restore
  test -d /fuseki-base/restore/databases/vocabulary
  count="$(find /fuseki-base/restore/databases/vocabulary -type f | wc -l)"
  [ "$count" -gt 0 ] || { echo "restored dataset is empty" >&2; exit 1; }
  rm -rf /fuseki-base/databases/.rollback
  mkdir -p /fuseki-base/databases/.rollback
  rollback() {
    find /fuseki-base/databases -mindepth 1 -maxdepth 1 ! -name .rollback -exec rm -rf {} +
    if [ -d /fuseki-base/databases/.rollback ]; then
      mv /fuseki-base/databases/.rollback/* /fuseki-base/databases/ 2>/dev/null || true
    fi
    rm -rf /fuseki-base/databases/.rollback /fuseki-base/restore
  }
  trap rollback EXIT
  for entry in /fuseki-base/databases/* /fuseki-base/databases/.[!.]*; do
    [ -e "$entry" ] || continue
    case "$entry" in */.rollback) continue;; esac
    mv "$entry" /fuseki-base/databases/.rollback/
  done
  cp -R /fuseki-base/restore/databases/. /fuseki-base/databases/
  rm -rf /fuseki-base/databases/.rollback /fuseki-base/restore
  trap - EXIT
' < "$BACKUP"

docker compose up -d store >/dev/null
for _ in $(seq 1 60); do
  if docker compose exec -T store sh -c 'exec 3<>/dev/tcp/127.0.0.1/3030' 2>/dev/null; then break; fi
  sleep 2
done
docker compose up -d backend-store-down backend >/dev/null
echo "[restore] restored $BACKUP" >&2
