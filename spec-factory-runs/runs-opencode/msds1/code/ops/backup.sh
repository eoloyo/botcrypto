#!/usr/bin/env bash
# Backs up all named graphs of the Vocabulary Manager store to a tar.gz archive.
# The archive holds manifest.tsv (graph, triple count, file) and one N-Triples
# file per graph. The copy target is configurable and lives outside the host:
# set BACKUP_TARGET to a mounted external path or an rsync destination.
set -euo pipefail

OUT="${1:-vocabulary-backup-$(date -u +%Y%m%dT%H%M%SZ).tar.gz}"
FUSEKI_URL="${FUSEKI_URL:-http://store:3030}"
DATASET="${DATASET:-vocabulary}"
FUSEKI_READ_USER="${FUSEKI_READ_USER:-readuser}"
FUSEKI_READ_PASSWORD="${FUSEKI_READ_PASSWORD:?FUSEKI_READ_PASSWORD is required}"
BACKUP_TARGET="${BACKUP_TARGET:-}"

CURL=(curl --noproxy '*' -sS -u "${FUSEKI_READ_USER}:${FUSEKI_READ_PASSWORD}")

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
mkdir -p "$WORK/data"

encode() {
  printf '%s' "$1" | sed -e 's/%/%25/g' -e 's/:/%3A/g' -e 's|/|%2F|g' -e 's/#/%23/g' \
    -e 's/?/%3F/g' -e 's/&/%26/g' -e 's/=/%3D/g' -e 's/+/%2B/g' -e 's/ /%20/g'
}

graph_json="$("${CURL[@]}" -H 'Accept: application/sparql-results+json' \
  --data-urlencode 'query=SELECT DISTINCT ?g WHERE { GRAPH ?g { ?s ?p ?o } }' \
  "${FUSEKI_URL}/${DATASET}/query")"
graphs="$(printf '%s' "$graph_json" |
  grep -o '"value"[[:space:]]*:[[:space:]]*"[^"]*"' |
  sed -E 's/.*"value"[[:space:]]*:[[:space:]]*"([^"]*)"/\1/' |
  sort)"

{
  echo "# vocabulary-manager backup"
  echo "# dataset=${DATASET}"
  echo "# created=$(date -u +%Y-%m-%dT%H:%M:%SZ)"
  echo -e "graph\ttriples\tfile"
} > "${WORK}/manifest.tsv"

index=0
while IFS= read -r graph; do
  [ -n "$graph" ] || continue
  count_json="$("${CURL[@]}" -H 'Accept: application/sparql-results+json' \
    --data-urlencode "query=SELECT (COUNT(*) AS ?c) WHERE { GRAPH <${graph}> { ?s ?p ?o } }" \
    "${FUSEKI_URL}/${DATASET}/query")"
  count="$(printf '%s' "$count_json" |
    grep -o '"value"[[:space:]]*:[[:space:]]*"[0-9][0-9]*"' |
    sed -E 's/.*"([0-9]+)"/\1/' | head -1)"
  count="${count:-0}"
  file="graph-${index}.nt"
  encoded="$(encode "$graph")"
  "${CURL[@]}" -H 'Accept: application/n-triples' \
    "${FUSEKI_URL}/${DATASET}/data?graph=${encoded}" > "${WORK}/data/${file}"
  actual_lines="$(wc -l < "${WORK}/data/${file}" | tr -d ' ')"
  if [ "$actual_lines" != "$count" ]; then
    echo "backup failed: graph ${graph} count ${count} but downloaded ${actual_lines} triples" >&2
    exit 1
  fi
  printf '%s\t%s\t%s\n' "$graph" "$count" "$file" >> "${WORK}/manifest.tsv"
  index=$((index + 1))
done <<< "$graphs"

mkdir -p "$(dirname "$OUT")"
tar -czf "$OUT" -C "$WORK" manifest.tsv data
sha256sum "$OUT" > "${OUT}.sha256"

if [ -n "$BACKUP_TARGET" ]; then
  if printf '%s' "$BACKUP_TARGET" | grep -q ':'; then
    command -v rsync >/dev/null 2>&1 || {
      echo "rsync is required for remote BACKUP_TARGET ${BACKUP_TARGET}" >&2
      exit 1
    }
    rsync -a "$OUT" "${OUT}.sha256" "${BACKUP_TARGET%/}/"
  else
    mkdir -p "$BACKUP_TARGET"
    cp -a "$OUT" "${OUT}.sha256" "${BACKUP_TARGET}/"
  fi
fi

echo "backup written: ${OUT} (${index} graphs)"
