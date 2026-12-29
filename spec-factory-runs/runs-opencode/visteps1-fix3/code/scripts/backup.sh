#!/usr/bin/env bash
# Daily backup of the whole vocabulary store (Q3). Triggers the Fuseki online
# backup of the dataset and copies the resulting .nq.gz out of the container
# into a host directory (default: backups/ next to this script), so the backup
# lives outside the container. In production the operations schedule copies it
# off the host as well; the recovery point is 24 hours (Q3).
#
# Usage: bash scripts/backup.sh [target-directory]
set -u
SCRIPT_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
. "$SCRIPT_DIR/store-lib.sh"

TARGET="${1:-$WORK_DIR/backups}"
mkdir -p "$TARGET"

NAME=$(fuseki_run < "$SCRIPT_DIR/container/backup-inner.sh") || die "backup failed"
case "$NAME" in
  *ERROR*) die "$NAME" ;;
esac
[ -n "$NAME" ] || die "no backup file name returned"

fuseki_copy_out "/fuseki-base/backups/$NAME" "$TARGET/$NAME" || die "could not copy the backup out"
[ -s "$TARGET/$NAME" ] || die "the copied backup is empty"
echo "Backup written to $TARGET/$NAME"
