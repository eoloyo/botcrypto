#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
API="${API_URL:-http://localhost:18196/v1}"
UI="${UI_URL:-http://localhost:14433}"
TOKEN_URL="${TOKEN_URL:-http://localhost:18193/realms/simpl/protocol/openid-connect/token}"
TOKEN_CLIENT="${TOKEN_CLIENT:-vocabulary-tests}"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

log() { printf '[smoke] %s\n' "$*" >&2; }
fail() { printf '[smoke] FAIL: %s\n' "$*" >&2; exit 1; }

get_token() {
  local user="$1" client="${2:-$TOKEN_CLIENT}" response
  response="$(curl --noproxy '*' -fsS -X POST "$TOKEN_URL" \
    -H 'Content-Type: application/x-www-form-urlencoded' \
    --data-urlencode 'grant_type=password' \
    --data-urlencode "client_id=$client" \
    --data-urlencode "username=$user" \
    --data-urlencode 'password=Password1!')"
  python3 -c 'import json,sys; print(json.load(sys.stdin)["access_token"])' <<<"$response"
}

expect_status() {
  local expected="$1"; shift
  local actual
  actual="$(curl --noproxy '*' -sS -o "$TMP/body" -w '%{http_code}' "$@")"
  if [ "$actual" != "$expected" ]; then
    cat "$TMP/body" >&2 || true
    fail "expected HTTP $expected, got $actual for $*"
  fi
}

log "Obtaining tokens"
ADMIN_TOKEN="$(get_token ga-admin)"
VIEWER_TOKEN="$(get_token ga-viewer)"

RUN_ID="$(date +%s)$$"
NAME="Smoke${RUN_ID}"
NAME2="SmokeV${RUN_ID}"
cat > "$TMP/$NAME.ttl" <<TTL
@prefix ex: <https://example.org/smoke/$RUN_ID/> .
ex:Concept a ex:Thing .
TTL
cat > "$TMP/$NAME-v2.ttl" <<TTL
@prefix ex: <https://example.org/smoke/$RUN_ID/> .
ex:Concept a ex:Thing .
ex:Concept ex:label "version two" .
TTL

log "Creating vocabulary $NAME"
expect_status 201 -X POST "$API/vocabularies" \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -F "name=$NAME" -F 'description=Smoke vocabulary' -F 'changelog=Initial version.' \
  -F "vocabularyFile=@$TMP/$NAME.ttl;type=text/turtle"
grep -q '"version":1' "$TMP/body" || fail "create response has no version 1"

log "Creating version 2 of $NAME"
expect_status 201 -X POST "$API/vocabularies/$NAME/versions" \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -F 'description=Smoke vocabulary v2' -F 'changelog=Second version' \
  -F "vocabularyFile=@$TMP/$NAME-v2.ttl;type=text/turtle"

log "Listing vocabularies filtered by name"
expect_status 200 "$API/vocabularies?name=$NAME" -H "Authorization: Bearer $ADMIN_TOKEN"
grep -q "\"name\":\"$NAME\"" "$TMP/body" || fail "created vocabulary missing from list"

log "Downloading latest and selected version content"
expect_status 200 "$API/content/$NAME/versions/1" -H "Authorization: Bearer $ADMIN_TOKEN"
cmp -s "$TMP/body" "$TMP/$NAME.ttl" || fail "version 1 content differs from upload"
expect_status 200 "$API/content/$NAME" -H "Authorization: Bearer $ADMIN_TOKEN"
cmp -s "$TMP/body" "$TMP/$NAME-v2.ttl" || fail "latest content differs from upload"

log "Searching internal vocabularies"
expect_status 200 -X POST "$API/vocabularies/searches" \
  -H "Authorization: Bearer $ADMIN_TOKEN" -H 'Content-Type: application/json' \
  --data "{\"items\":[{\"name\":\"$NAME\"}]}"
grep -q "\"name\":\"$NAME\"" "$TMP/body" || fail "search did not find $NAME"

log "Registering and searching an external vocabulary"
EXT_URI="https://example.org/smoke/ext/$RUN_ID/#"
cat > "$TMP/$NAME2.ttl" <<TTL
@prefix ext: <$EXT_URI> .
ext:Thing a ext:Concept .
TTL
expect_status 201 -X POST "$API/external-vocabularies" \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -F "name=$NAME2" -F "namespaceUri=$EXT_URI" -F 'description=Smoke external' \
  -F "vocabularyFile=@$TMP/$NAME2.ttl;type=text/turtle"
expect_status 200 -X POST "$API/external-vocabulary/searches" \
  -H "Authorization: Bearer $ADMIN_TOKEN" -H 'Content-Type: application/json' \
  --data "{\"namespaceUris\":[\"$EXT_URI\"]}"
grep -q "\"name\":\"$NAME2\"" "$TMP/body" || fail "external search did not find $NAME2"
expect_status 204 -X DELETE "$API/external-vocabularies/$NAME2" \
  -H "Authorization: Bearer $ADMIN_TOKEN"

log "Checking role and authentication failures"
expect_status 403 -X POST "$API/vocabularies" \
  -H "Authorization: Bearer $VIEWER_TOKEN" \
  -F "name=Viewer${RUN_ID}" -F 'description=Forbidden' -F 'changelog=Initial version.' \
  -F "vocabularyFile=@$TMP/$NAME.ttl;type=text/turtle"
expect_status 401 "$API/vocabularies"

log "Checking backend health and proxy behaviour"
expect_status 200 "$API/health"
expect_status 404 "$UI/actuator"
expect_status 401 "$UI/v1/vocabularies"
actual="$(curl --noproxy '*' -sS -o "$TMP/body" -w '%{http_code}' -X TRACE "$UI/v1/vocabularies" -H "Authorization: Bearer $ADMIN_TOKEN")"
[ "$actual" = "405" ] || fail "TRACE through proxy returned $actual, expected 405"

log "Smoke checks passed for $NAME"
