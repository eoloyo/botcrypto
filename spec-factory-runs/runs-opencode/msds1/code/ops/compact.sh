#!/usr/bin/env bash
# Runs the Fuseki online compaction of the dataset and removes expired
# status-change receipts from the internal graph (D156, D176).
set -euo pipefail

FUSEKI_URL="${FUSEKI_URL:-http://store:3030}"
DATASET="${DATASET:-vocabulary}"
FUSEKI_ADMIN_USER="${FUSEKI_ADMIN_USER:-adminuser}"
FUSEKI_ADMIN_PASSWORD="${FUSEKI_ADMIN_PASSWORD:?FUSEKI_ADMIN_PASSWORD is required}"
COMPACT_TIMEOUT_SECONDS="${COMPACT_TIMEOUT_SECONDS:-300}"

CURL=(curl --noproxy '*' -sS -u "${FUSEKI_ADMIN_USER}:${FUSEKI_ADMIN_PASSWORD}")

# Expired receipt cleanup runs before compaction. The component does not store
# receipts today; the update is safe and removes any old receipt triple if present.
"${CURL[@]}" -X POST \
  --data-urlencode 'update=DELETE { GRAPH <urn:vocab:manager:internal> { ?r ?p ?o } } WHERE { GRAPH <urn:vocab:manager:internal> { ?r a <urn:vocab:manager:StatusChangeReceipt> ; <urn:vocab:manager:createdAt> ?t ; ?p ?o . FILTER(?t < NOW() - "PT1H"^^<http://www.w3.org/2001/XMLSchema#dayTimeDuration>) } }' \
  "${FUSEKI_URL}/${DATASET}/update" > /dev/null

response="$("${CURL[@]}" -X POST -D /tmp/compact-headers.$$ \
  "${FUSEKI_URL}/\$/compact/${DATASET}?deleteOld=true")"
task_id="$(printf '%s' "$response" | grep -o '"taskId"[[:space:]]*:[[:space:]]*"[^"]*"' |
  sed -E 's/.*"([^"]*)"/\1/' | head -1)"
rm -f /tmp/compact-headers.$$
if [ -z "$task_id" ]; then
  echo "compaction failed: no task id in response: ${response}" >&2
  exit 1
fi

elapsed=0
while [ "$elapsed" -lt "$COMPACT_TIMEOUT_SECONDS" ]; do
  task="$("${CURL[@]}" "${FUSEKI_URL}/\$/tasks/${task_id}")"
  if printf '%s' "$task" | grep -q '"finished"'; then
    if printf '%s' "$task" | grep -q '"success"[[:space:]]*:[[:space:]]*true'; then
      echo "compaction complete: dataset ${DATASET}, task ${task_id}"
      exit 0
    fi
    echo "compaction failed: ${task}" >&2
    exit 1
  fi
  sleep 1
  elapsed=$((elapsed + 1))
done

echo "compaction timed out after ${COMPACT_TIMEOUT_SECONDS}s (task ${task_id})" >&2
exit 1
