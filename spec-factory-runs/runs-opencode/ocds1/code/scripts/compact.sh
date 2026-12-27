#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
[ -f .env ] || { echo "missing .env; run bash stack.sh up first" >&2; exit 1; }
set -a; . ./.env; set +a

cutoff="$(date -u -d '1 hour ago' +%Y-%m-%dT%H:%M:%SZ)"
delete_query="PREFIX vm: <urn:simpl:vocabulary-manager:>
DELETE { GRAPH <urn:simpl:vocabulary-manager:graph:internal> { ?receipt ?p ?o } }
WHERE {
  GRAPH <urn:simpl:vocabulary-manager:graph:internal> {
    ?receipt a vm:Receipt ; vm:receiptTime ?time .
    FILTER(?time < \"$cutoff\")
    ?receipt ?p ?o .
  }
}"
docker compose exec -T backend sh -c "curl --noproxy '*' -fsS -X POST \
  -u 'updater:$FUSEKI_UPDATE_PASSWORD' \
  -H 'Content-Type: application/sparql-update' \
  --data-binary '$delete_query' \
  'http://store:3030/vocabulary/update'" >/dev/null

response="$(docker compose exec -T backend sh -c "curl --noproxy '*' -fsS -X POST \
  -u 'updater:$FUSEKI_UPDATE_PASSWORD' \
  'http://store:3030/\$/compact/vocabulary?deleteOld=true'")"
printf '%s\n' "$response"
