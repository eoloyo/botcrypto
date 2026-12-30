#!/usr/bin/env bash
# Compaction of the vocabulary store (D156): removes status receipts older than
# one hour (D176) and runs the Fuseki online compaction (/$/compact with
# deleteOld=true), then removes any older dataset generations that are still
# there and verifies that exactly one generation remains and the store answers.
# The script exits non-zero instead of reporting success when no space was
# freed. No downtime. Run it after the daily backup of Q3; an example weekly
# schedule is in scripts/schedule.example.crontab. Per D193 the read and update
# store users may also start a compaction; the store is on the internal network
# only (D83).
#
# Usage: bash scripts/compact.sh
set -u
SCRIPT_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
. "$SCRIPT_DIR/store-lib.sh"

CUTOFF=$(date -u -d '1 hour ago' +%Y-%m-%dT%H:%M:%SZ 2>/dev/null || date -u -v-1H +%Y-%m-%dT%H:%M:%SZ)
OUT=$(fuseki_run CUTOFF="$CUTOFF" < "$SCRIPT_DIR/container/compact-inner.sh")
RC=$?
printf '%s\n' "$OUT"
[ "$RC" -eq 0 ] || die "compaction failed (see above)"
echo "Compaction completed."
