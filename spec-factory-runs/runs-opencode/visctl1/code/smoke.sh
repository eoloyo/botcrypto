#!/usr/bin/env bash
# Smoke test of the main flow (build profile finish line): token for ga-admin, create a
# vocabulary, create a new version, list, download, search; ga-viewer gets 403 on create;
# no token gets 401. Every run uses its own vocabulary name (E4: the store is never reset).
set -euo pipefail
cd "$(dirname "$0")"

API=${API_URL:-http://localhost:8196/v1}
TOKEN_URL=${TOKEN_URL:-http://localhost:8193/realms/simpl/protocol/openid-connect/token}
UI=${UI_URL:-http://localhost:4433}
RUN=$(date +%s)
NAME="Smoke${RUN}"
FAIL=0

token() { # user client
  curl -s -X POST "$TOKEN_URL" -d grant_type=password -d "client_id=$2" -d "username=$1" \
    -d password='Password1!' | python3 -c "import sys,json; print(json.load(sys.stdin)['access_token'])"
}
check() { # label expected actual
  if [ "$2" = "$3" ]; then echo "ok: $1 ($3)"; else echo "FAIL: $1 expected $2 got $3"; FAIL=1; fi
}

ADMIN=$(token ga-admin vocabulary-tests)
VIEWER=$(token ga-viewer vocabulary-tests)

check "no token gives 401" 401 "$(curl -s -o /dev/null -w '%{http_code}' "$API/vocabularies")"

cat > /tmp/smoke-v1.ttl <<TTL
@prefix skos: <http://www.w3.org/2004/02/skos/core#> .
@prefix smoke: <http://example.org/smoke${RUN}#> .
smoke:Scheme a skos:ConceptScheme ; skos:prefLabel "Smoke"@en .
TTL

CODE=$(curl -s -o /tmp/smoke-create.json -w '%{http_code}' -X POST "$API/vocabularies" \
  -H "Authorization: Bearer $ADMIN" -F "name=$NAME" -F "description=Smoke vocabulary" \
  -F "changelog=Initial version." -F "vocabularyFile=@/tmp/smoke-v1.ttl;type=text/turtle")
check "create vocabulary" 201 "$CODE"

cat > /tmp/smoke-v2.ttl <<TTL
@prefix skos: <http://www.w3.org/2004/02/skos/core#> .
@prefix smoke: <http://example.org/smoke${RUN}#> .
smoke:Scheme a skos:ConceptScheme ; skos:prefLabel "Smoke v2"@en .
TTL
CODE=$(curl -s -o /tmp/smoke-v2.json -w '%{http_code}' -X POST "$API/vocabularies/$NAME/versions" \
  -H "Authorization: Bearer $ADMIN" -F "description=Smoke vocabulary v2" -F "changelog=Second version" \
  -F "vocabularyFile=@/tmp/smoke-v2.ttl;type=text/turtle")
check "create new version" 201 "$CODE"

CODE=$(curl -s -o /tmp/smoke-list.json -w '%{http_code}' -H "Authorization: Bearer $ADMIN" "$API/vocabularies?name=$NAME")
check "list" 200 "$CODE"
python3 -c "import json; d=json.load(open('/tmp/smoke-list.json')); assert d['total']>=1 and d['items'][0]['name']=='$NAME', d; print('ok: list finds $NAME, version', d['items'][0]['version'])" || FAIL=1

CODE=$(curl -s -o /tmp/smoke-dl.ttl -w '%{http_code}' -H "Authorization: Bearer $ADMIN" "$API/content/$NAME")
check "download" 200 "$CODE"
grep -q "Smoke v2" /tmp/smoke-dl.ttl && echo "ok: download holds the latest content" || { echo "FAIL: download content"; FAIL=1; }

CODE=$(curl -s -o /tmp/smoke-search.json -w '%{http_code}' -X POST "$API/vocabularies/searches" \
  -H "Authorization: Bearer $ADMIN" -H 'Content-Type: application/json' -d "{\"items\":[{\"name\":\"$NAME\"}]}")
check "search" 200 "$CODE"
python3 -c "import json; d=json.load(open('/tmp/smoke-search.json')); assert d['total']==1 and d['items'][0]['latest'] is True, d; print('ok: search resolves the latest version')" || FAIL=1

CODE=$(curl -s -o /dev/null -w '%{http_code}' -X POST "$API/vocabularies" \
  -H "Authorization: Bearer $VIEWER" -F "name=Viewer${RUN}" -F "description=x" -F "changelog=y" \
  -F "vocabularyFile=@/tmp/smoke-v1.ttl;type=text/turtle")
check "ga-viewer gets 403 on create" 403 "$CODE"

CODE=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $ADMIN" "$API/actuator/prometheus")
check "actuator through the proxy gives 404" 404 "$CODE"

CODE=$(curl -s -o /dev/null -w '%{http_code}' "$UI/")
check "UI answers" 200 "$CODE"

if [ "$FAIL" = 0 ]; then echo "SMOKE OK"; else echo "SMOKE FAILED"; exit 1; fi
