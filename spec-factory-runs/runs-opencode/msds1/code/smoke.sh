#!/usr/bin/env bash
# Smoke test of the running Vocabulary Manager stack.
# It creates its own uniquely named data and does not reset the store.
set -euo pipefail

API_URL="${API_URL:-http://localhost:8196/v1}"
UI_URL="${UI_URL:-http://localhost:4433}"
TOKEN_URL="${TOKEN_URL:-http://localhost:8193/realms/simpl/protocol/openid-connect/token}"
TOKEN_CLIENT="${TOKEN_CLIENT:-vocabulary-tests}"
ADMIN_USER="${ADMIN_USER:-ga-admin}"
VIEWER_USER="${VIEWER_USER:-ga-viewer}"
PASSWORD="${PASSWORD:-Password1!}"
curl_local() {
  curl --noproxy '*' -sS "$@"
}

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

RUN_ID="$(date +%s)$(printf '%04d' $((RANDOM % 10000)))"
VOCAB_NAME="SmokeVocab${RUN_ID}"
EXT_NAME="SmokeExt${RUN_ID}"

fail() {
  echo "SMOKE FAIL: $*" >&2
  exit 1
}

expect_status() {
  local expected="$1"
  local actual="$2"
  local label="$3"
  if [ "$actual" != "$expected" ]; then
    fail "$label returned HTTP $actual, expected $expected"
  fi
}

token_for() {
  local user="$1"
  curl_local -X POST "$TOKEN_URL" \
    -d "grant_type=password" \
    -d "client_id=${TOKEN_CLIENT}" \
    -d "username=${user}" \
    -d "password=${PASSWORD}" \
    -d "scope=openid" |
    python3 -c 'import json,sys; print(json.load(sys.stdin)["access_token"])'
}

status_of() {
  curl_local -o /dev/null -w '%{http_code}' "$@"
}

echo "Smoke run id: ${RUN_ID}"

# 1. Health and served contract.
health_code="$(status_of "${API_URL}/health")"
expect_status 200 "$health_code" "GET /v1/health"

openapi_code="$(status_of "${API_URL}/openapi.yaml")"
expect_status 200 "$openapi_code" "GET /v1/openapi.yaml"

# 2. The management port is not forwarded by the proxy (D190).
actuator_code="$(status_of "${UI_URL}/actuator/prometheus")"
expect_status 404 "$actuator_code" "GET /actuator/prometheus through the proxy"

# 3. No token gives 401.
no_token_body="${TMP_DIR}/no-token.json"
no_token_code="$(curl_local -o "$no_token_body" -w '%{http_code}' "${API_URL}/vocabularies")"
expect_status 401 "$no_token_code" "GET /v1/vocabularies without a token"
python3 - "$no_token_body" <<'PY'
import json, sys
body = json.load(open(sys.argv[1]))
assert body["type"] == "urn:problem-type:simpl:unauthorized", body
assert body["title"] == "Unauthorized", body
PY

ADMIN_TOKEN="$(token_for "$ADMIN_USER")"
VIEWER_TOKEN="$(token_for "$VIEWER_USER")"
[ -n "$ADMIN_TOKEN" ] || fail "no admin token"
[ -n "$VIEWER_TOKEN" ] || fail "no viewer token"

cat > "${TMP_DIR}/v1.ttl" <<'TTL'
@prefix ex: <http://example.org/smoke#> .
@prefix skos: <http://www.w3.org/2004/02/skos/core#> .
ex:Scheme a skos:ConceptScheme ;
    skos:prefLabel "Smoke scheme"@en .
TTL

cat > "${TMP_DIR}/v2.ttl" <<'TTL'
@prefix ex: <http://example.org/smoke#> .
@prefix skos: <http://www.w3.org/2004/02/skos/core#> .
ex:Scheme a skos:ConceptScheme ;
    skos:prefLabel "Smoke scheme"@en ;
    skos:definition "Second smoke version"@en .
TTL

# 4. Admin creates a vocabulary (version 1, ACTIVE).
create_body="${TMP_DIR}/create.json"
create_code="$(curl_local -o "$create_body" -w '%{http_code}' -X POST "${API_URL}/vocabularies" \
  -H "Authorization: Bearer ${ADMIN_TOKEN}" \
  -F "name=${VOCAB_NAME}" \
  -F "description=Smoke test vocabulary" \
  -F "changelog=Initial version." \
  -F "vocabularyFile=@${TMP_DIR}/v1.ttl;type=text/turtle")"
expect_status 201 "$create_code" "POST /v1/vocabularies"
python3 - "$create_body" "$VOCAB_NAME" <<'PY'
import json, sys
body = json.load(open(sys.argv[1]))
assert body["name"] == sys.argv[2], body
assert body["version"] == 1, body
assert body["status"] == "ACTIVE", body
assert body["createdBy"], body
PY

# 5. Admin creates version 2.
version_body="${TMP_DIR}/version.json"
version_code="$(curl_local -o "$version_body" -w '%{http_code}' -X POST \
  "${API_URL}/vocabularies/${VOCAB_NAME}/versions" \
  -H "Authorization: Bearer ${ADMIN_TOKEN}" \
  -F "description=Second smoke description" \
  -F "changelog=Second smoke change" \
  -F "vocabularyFile=@${TMP_DIR}/v2.ttl;type=text/turtle")"
expect_status 201 "$version_code" "POST /v1/vocabularies/${VOCAB_NAME}/versions"
python3 - "$version_body" <<'PY'
import json, sys
body = json.load(open(sys.argv[1]))
assert body["version"] == 2, body
assert body["status"] == "ACTIVE", body
assert "validationWarnings" in body, body
PY

# 6. Versions list shows version 2 ACTIVE and version 1 DEPRECATED.
versions_body="${TMP_DIR}/versions.json"
versions_code="$(curl_local -o "$versions_body" -w '%{http_code}' \
  -H "Authorization: Bearer ${ADMIN_TOKEN}" \
  "${API_URL}/vocabularies/${VOCAB_NAME}/versions?pageSize=20")"
expect_status 200 "$versions_code" "GET versions"
python3 - "$versions_body" <<'PY'
import json, sys
body = json.load(open(sys.argv[1]))
by_version = {item["version"]: item for item in body["items"]}
assert by_version[2]["status"] == "ACTIVE", body
assert by_version[1]["status"] == "DEPRECATED", body
PY

# 7. List includes the vocabulary.
list_body="${TMP_DIR}/list.json"
list_code="$(curl_local -o "$list_body" -w '%{http_code}' \
  -H "Authorization: Bearer ${ADMIN_TOKEN}" \
  "${API_URL}/vocabularies?name=${VOCAB_NAME}&pageSize=20")"
expect_status 200 "$list_code" "GET /v1/vocabularies"
python3 - "$list_body" "$VOCAB_NAME" <<'PY'
import json, sys
body = json.load(open(sys.argv[1]))
names = [item["name"] for item in body["items"]]
assert sys.argv[2] in names, body
PY

# 8. Download latest content.
download_file="${TMP_DIR}/download.ttl"
download_code="$(curl_local -o "$download_file" -w '%{http_code}' \
  -H "Authorization: Bearer ${ADMIN_TOKEN}" \
  -H "Accept: text/turtle" \
  "${API_URL}/content/${VOCAB_NAME}")"
expect_status 200 "$download_code" "GET /v1/content/${VOCAB_NAME}"
grep -q 'Second smoke version' "$download_file" || fail "downloaded content is not the latest version"

# 9. Search finds the vocabulary.
search_body="${TMP_DIR}/search.json"
search_code="$(curl_local -o "$search_body" -w '%{http_code}' -X POST \
  "${API_URL}/vocabularies/searches" \
  -H "Authorization: Bearer ${ADMIN_TOKEN}" \
  -H "Content-Type: application/json" \
  -d "{\"items\":[{\"name\":\"${VOCAB_NAME}\"}]}")"
expect_status 200 "$search_code" "POST /v1/vocabularies/searches"
python3 - "$search_body" "$VOCAB_NAME" <<'PY'
import json, sys
body = json.load(open(sys.argv[1]))
assert body["total"] == 1, body
assert body["items"][0]["name"] == sys.argv[2], body
PY

# 10. External vocabulary registration, list and removal.
ext_body="${TMP_DIR}/external.json"
ext_code="$(curl_local -o "$ext_body" -w '%{http_code}' -X POST "${API_URL}/external-vocabularies" \
  -H "Authorization: Bearer ${ADMIN_TOKEN}" \
  -F "name=${EXT_NAME}" \
  -F "namespaceUri=https://example.org/smoke/${RUN_ID}#" \
  -F "aliasUris=https://example.org/smoke-alias/${RUN_ID}#" \
  -F "description=Smoke external vocabulary" \
  -F "vocabularyFile=@${TMP_DIR}/v1.ttl;type=text/turtle")"
expect_status 201 "$ext_code" "POST /v1/external-vocabularies"
delete_code="$(curl_local -o /dev/null -w '%{http_code}' -X DELETE \
  -H "Authorization: Bearer ${ADMIN_TOKEN}" \
  "${API_URL}/external-vocabularies/${EXT_NAME}")"
expect_status 204 "$delete_code" "DELETE /v1/external-vocabularies/${EXT_NAME}"

# 11. A viewer cannot create (403).
viewer_body="${TMP_DIR}/viewer.json"
viewer_code="$(curl_local -o "$viewer_body" -w '%{http_code}' -X POST "${API_URL}/vocabularies" \
  -H "Authorization: Bearer ${VIEWER_TOKEN}" \
  -F "name=ViewerDenied${RUN_ID}" \
  -F "description=Must be refused" \
  -F "changelog=Initial version." \
  -F "vocabularyFile=@${TMP_DIR}/v1.ttl;type=text/turtle")"
expect_status 403 "$viewer_code" "POST /v1/vocabularies as ga-viewer"
python3 - "$viewer_body" <<'PY'
import json, sys
body = json.load(open(sys.argv[1]))
assert body["type"] == "urn:problem-type:simpl:forbidden", body
assert body["title"] == "Forbidden", body
PY

# 12. No token cannot create (401).
no_token_create_code="$(status_of -X POST "${API_URL}/vocabularies" \
  -F "name=NoToken${RUN_ID}" -F "description=x" -F "changelog=x" \
  -F "vocabularyFile=@${TMP_DIR}/v1.ttl;type=text/turtle")"
expect_status 401 "$no_token_create_code" "POST /v1/vocabularies without a token"

echo "SMOKE OK: ${VOCAB_NAME} (versions 1 and 2), external registration, 401 and 403 checks passed."
