#!/usr/bin/env bash
# Restore of the vocabulary store from a backup file (Q3). The backup is loaded
# into a new dataset, the triple count is checked against the live dataset, and
# only then the live graph is replaced in one atomic update. A restore that
# would leave the store emptier than before is refused. The round trip is
# tested on every build (see QUALITY.md).
#
# Usage: bash scripts/restore.sh <backup.nq.gz>
set -u
SCRIPT_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
. "$SCRIPT_DIR/store-lib.sh"

BACKUP="${1:-}"
[ -n "$BACKUP" ] || die "usage: bash scripts/restore.sh <backup.nq.gz>"
[ -s "$BACKUP" ] || die "no such backup file: $BACKUP"

TARGET=/fuseki-base/restore/backup.nq.gz
docker compose -p "$PROJECT" exec -T fuseki mkdir -p /fuseki-base/restore || die "cannot reach the fuseki container"
# docker cp keeps the host owner and mode; the fuseki process runs as uid 9008,
# so the copy must be world readable. Work on a temporary copy.
TMPHOST=$(mktemp)
cp "$BACKUP" "$TMPHOST" || die "cannot read the backup"
chmod 644 "$TMPHOST"
fuseki_copy_in "$TMPHOST" "$TARGET" || die "cannot copy the backup into the container"
rm -f "$TMPHOST"

OUT=$(fuseki_run BACKUP_GZ="$TARGET" < "$SCRIPT_DIR/container/restore-inner.sh")
RC=$?
printf '%s\n' "$OUT"
[ "$RC" -eq 0 ] || die "restore aborted (see above); the live data was not changed"
case "$OUT" in
  *RESTORE-OK*) echo "Restore completed." ;;
  *) die "restore did not confirm success" ;;
esac
