# Inner script of backup.sh. Runs inside the fuseki container (bash -s).
# Triggers the Fuseki online backup of the vocabulary dataset, waits for the
# task to finish, and prints the name of the new backup file in
# /fuseki-base/backups. Env: STORE_ADMIN_PASSWORD (from .env).
set -u
A="--user=vm-admin --password=$STORE_ADMIN_PASSWORD"
BASE="http://localhost:3030"
BEFORE=$(ls /fuseki-base/backups/ 2>/dev/null | sort)

RESP=$(wget -q -O - $A --post-data="" "$BASE/\$/backup/vocabulary") || {
  echo "ERROR: could not start the backup" >&2
  exit 1
}
TID=$(printf '%s' "$RESP" | grep -oE '"taskId" : "[0-9]+"' | grep -oE '[0-9]+')
[ -n "$TID" ] || { echo "ERROR: no task id in: $RESP" >&2; exit 1; }

i=0
while [ "$i" -lt 60 ]; do
  TASK=$(wget -q -O - $A "$BASE/\$/tasks/$TID")
  if printf '%s' "$TASK" | grep -q '"finished"'; then
    if printf '%s' "$TASK" | grep -q '"success" : true'; then
      break
    fi
    echo "ERROR: backup task $TID failed: $TASK" >&2
    exit 1
  fi
  i=$((i + 1))
  sleep 2
done
[ "$i" -lt 60 ] || { echo "ERROR: backup task $TID did not finish in time" >&2; exit 1; }

NEW=$(ls /fuseki-base/backups/ | sort | comm -13 <(printf '%s\n' "$BEFORE") -)
NEW=$(printf '%s\n' "$NEW" | grep -E '\.nq\.gz$' | head -1)
[ -n "$NEW" ] || { echo "ERROR: no new backup file appeared" >&2; exit 1; }
echo "$NEW"
