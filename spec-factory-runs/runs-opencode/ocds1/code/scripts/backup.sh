#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
TARGET="${BACKUP_TARGET:-/var/backups/vocabulary-manager}"
mkdir -p "$TARGET"
STAMP="$(date -u +%Y%m%dT%H%M%SZ)"
OUT="$TARGET/vocabulary-store-$STAMP.tar.gz"
docker compose exec -T store tar -czf - -C /fuseki-base databases > "$OUT.tmp"
mv "$OUT.tmp" "$OUT"
chmod 600 "$OUT"
printf '%s\n' "$OUT"
