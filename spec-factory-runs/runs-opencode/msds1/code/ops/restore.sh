#!/usr/bin/env bash
# Restores a backup archive into a new Fuseki dataset, checks every graph count,
# and only then replaces the target dataset content. Stop the backend (or scale
# it to 0) before running this script, and start it again after the script ends.
# The original dataset is left untouched if the new dataset load or count check fails.
set -euo pipefail

ARCHIVE="${1:?usage: restore.sh BACKUP.tar.gz}"
FUSEKI_URL="${FUSEKI_URL:-http://store:3030}"
DATASET="${DATASET:-vocabulary}"
FUSEKI_ADMIN_USER="${FUSEKI_ADMIN_USER:-adminuser}"
FUSEKI_ADMIN_PASSWORD="${FUSEKI_ADMIN_PASSWORD:?FUSEKI_ADMIN_PASSWORD is required}"
TEMP_DATASET="${TEMP_DATASET:-${DATASET}_restore_$(date -u +%Y%m%dT%H%M%SZ)}"

CURL=(curl --noproxy '*' -sS -u "${FUSEKI_ADMIN_USER}:${FUSEKI_ADMIN_PASSWORD}")

encode() {
  printf '%s' "$1" | sed -e 's/%/%25/g' -e 's/:/%3A/g' -e 's|/|%2F|g' -e 's/#/%23/g' \
    -e 's/?/%3F/g' -e 's/&/%26/g' -e 's/=/%3D/g' -e 's/+/%2B/g' -e 's/ /%20/g'
}

count_graph() {
  local ds="$1"
  local graph="$2"
  local json
  json="$("${CURL[@]}" -H 'Accept: application/sparql-results+json' \
    --data-urlencode "query=SELECT (COUNT(*) AS ?c) WHERE { GRAPH <${graph}> { ?s ?p ?o } }" \
    "${FUSEKI_URL}/${ds}/query")"
  printf '%s' "$json" | grep -o '"value"[[:space:]]*:[[:space:]]*"[0-9][0-9]*"' |
    sed -E 's/.*"([0-9]+)"/\1/' | head -1
}

load_graphs() {
  local ds="$1"
  local work="$2"
  local graph count file encoded
  while IFS=$'\t' read -r graph count file; do
    case "$graph" in
      \#*|graph) continue ;;
    esac
    [ -n "$graph" ] || continue
    encoded="$(encode "$graph")"
    "${CURL[@]}" -X PUT -H 'Content-Type: application/n-triples' \
      --data-binary "@${work}/data/${file}" \
      "${FUSEKI_URL}/${ds}/data?graph=${encoded}" > /dev/null
  done < "${work}/manifest.tsv"
}

verify_counts() {
  local ds="$1"
  local work="$2"
  local graph count file actual
  while IFS=$'\t' read -r graph count file; do
    case "$graph" in
      \#*|graph) continue ;;
    esac
    [ -n "$graph" ] || continue
    actual="$(count_graph "$ds" "$graph")"
    actual="${actual:-0}"
    if [ "$actual" != "$count" ]; then
      echo "count mismatch in ${ds}: graph ${graph} expected ${count} got ${actual}" >&2
      return 1
    fi
  done < "${work}/manifest.tsv"
  return 0
}

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
tar -xzf "$ARCHIVE" -C "$WORK"
[ -f "${WORK}/manifest.tsv" ] || {
  echo "restore failed: manifest.tsv is missing from ${ARCHIVE}" >&2
  exit 1
}

# Load into a new dataset first and check all counts there.
create_code="$("${CURL[@]}" -X POST -o /dev/null -w '%{http_code}' \
  "${FUSEKI_URL}/\$/datasets?dbName=${TEMP_DATASET}&dbType=tdb2")"
if [ "$create_code" != "200" ] && [ "$create_code" != "201" ]; then
  echo "restore failed: could not create temporary dataset ${TEMP_DATASET} (HTTP ${create_code})" >&2
  exit 1
fi

cleanup_temp() {
  "${CURL[@]}" -X DELETE "${FUSEKI_URL}/\$/datasets/${TEMP_DATASET}" > /dev/null 2>&1 || true
}

if ! load_graphs "$TEMP_DATASET" "$WORK" || ! verify_counts "$TEMP_DATASET" "$WORK"; then
  cleanup_temp
  echo "restore aborted: original dataset ${DATASET} was not changed" >&2
  exit 1
fi

echo "verified backup in new dataset ${TEMP_DATASET}; replacing ${DATASET}"

# The backup is verified. Replace the target content, with a rollback attempt.
replace_target() {
  "${CURL[@]}" -X POST --data-urlencode 'update=CLEAR ALL' \
    "${FUSEKI_URL}/${DATASET}/update" > /dev/null
  load_graphs "$DATASET" "$WORK"
  verify_counts "$DATASET" "$WORK"
}

if ! replace_target; then
  echo "replace failed; retrying once from the verified backup" >&2
  if ! replace_target; then
    cleanup_temp
    echo "restore failed while replacing ${DATASET}; reload the archive again" >&2
    exit 1
  fi
fi

cleanup_temp
echo "restore complete: ${DATASET} replaced from ${ARCHIVE}"
