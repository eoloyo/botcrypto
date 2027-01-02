#!/usr/bin/env bash
# Smoke test of the Vocabulary Manager stack (finish line of the build profile).
# Runs the main flow end to end against the published ports: token for ga-admin,
# create a vocabulary, create a new version, list, download, search, then the
# negative checks: ga-viewer gets 403 on create, no token gets 401.
# Exits 0 when every check passes, 1 otherwise. Safe to run repeatedly: every run
# uses a unique vocabulary name.
set -u

API="${API_URL:-http://localhost:8196/v1}"
TOKEN_URL="${TOKEN_URL:-http://localhost:8193/realms/simpl/protocol/openid-connect/token}"
CLIENT="${TOKEN_CLIENT:-vocabulary-tests}"
PASSWORD="${SMOKE_PASSWORD:-Password1!}"
RUN="Smoke$(date +%s)$$"
FAILURES=0

pass() { printf 'PASS %s\n' "$1"; }
fail() { printf 'FAIL %s: %s\n' "$1" "$2"; FAILURES=$((FAILURES + 1)); }

token_for() {
  curl -sS -X POST "$TOKEN_URL" \
    --data-urlencode "grant_type=password" \
    --data-urlencode "client_id=$CLIENT" \
    --data-urlencode "username=$1" \
    --data-urlencode "password=$PASSWORD" \
    | python3 -c 'import json,sys; print(json.load(sys.stdin).get("access_token", ""))' 2>/dev/null
}

# status <expected> <description> <curl args...>
status() {
  local expected="$1"; local desc="$2"; shift 2
  local out code
  out=$(curl -sS -o /tmp/smoke-body.$$ -w '%{http_code}' "$@" 2>/tmp/smoke-err.$$)
  code=$?
  if [ "$code" -ne 0 ]; then
    fail "$desc" "curl failed: $(cat /tmp/smoke-err.$$)"
    return 1
  fi
  if [ "$out" = "$expected" ]; then
    pass "$desc (HTTP $out)"
    return 0
  fi
  fail "$desc" "expected HTTP $expected, got $out: $(head -c 300 /tmp/smoke-body.$$)"
  return 1
}

ADMIN=$(token_for ga-admin)
VIEWER=$(token_for ga-viewer)
if [ -z "$ADMIN" ] || [ -z "$VIEWER" ]; then
  fail "tokens" "could not get tokens from $TOKEN_URL"
  exit 1
fi
pass "tokens for ga-admin and ga-viewer"

TTL1='@prefix ex: <https://example.eu/smoke#> .
ex:Smoke a ex:Vocabulary .
'
TTL2='@prefix ex: <https://example.eu/smoke#> .
ex:Smoke a ex:Vocabulary .
ex:Smoke ex:version 2 .
'

# 1. No token gets 401.
status 401 "no token on list" "$API/vocabularies"

# 2. ga-viewer gets 403 on create.
printf '%s' "$TTL1" > /tmp/smoke-v1.$$.ttl
status 403 "viewer create" -X POST "$API/vocabularies" \
  -H "Authorization: Bearer $VIEWER" \
  -F "name=${RUN}a" -F "description=smoke" -F "changelog=initial" \
  -F "vocabularyFile=@/tmp/smoke-v1.$$.ttl;type=text/turtle"

# 3. ga-admin creates a vocabulary.
if status 201 "admin create" -X POST "$API/vocabularies" \
  -H "Authorization: Bearer $ADMIN" \
  -F "name=${RUN}a" -F "description=smoke" -F "changelog=initial" \
  -F "vocabularyFile=@/tmp/smoke-v1.$$.ttl;type=text/turtle"; then
  grep -q "\"version\":1" /tmp/smoke-body.$$ && pass "create body has version 1" \
    || fail "create body" "$(head -c 200 /tmp/smoke-body.$$)"
fi

# 4. Create a new version.
printf '%s' "$TTL2" > /tmp/smoke-v2.$$.ttl
if status 201 "admin new version" -X POST "$API/vocabularies/${RUN}a/versions" \
  -H "Authorization: Bearer $ADMIN" \
  -F "description=smoke 2" -F "changelog=second" \
  -F "vocabularyFile=@/tmp/smoke-v2.$$.ttl;type=text/turtle"; then
  grep -q "\"version\":2" /tmp/smoke-body.$$ && pass "new version body has version 2" \
    || fail "new version body" "$(head -c 200 /tmp/smoke-body.$$)"
fi

# 5. List shows the vocabulary.
if status 200 "list" "$API/vocabularies?page=1&pageSize=100" -H "Authorization: Bearer $ADMIN"; then
  grep -q "${RUN}a" /tmp/smoke-body.$$ && pass "list contains the vocabulary" \
    || fail "list content" "vocabulary not in list"
fi

# 6. Download returns the uploaded bytes of the latest version.
if status 200 "download" "$API/content/${RUN}a" -H "Authorization: Bearer $ADMIN"; then
  if cmp -s /tmp/smoke-body.$$ /tmp/smoke-v2.$$.ttl; then
    pass "download bytes match version 2"
  else
    fail "download bytes" "content differs from the uploaded file"
  fi
fi

# 7. Search finds the vocabulary and its versions.
if status 200 "search" -X POST "$API/vocabularies/searches" \
  -H "Authorization: Bearer $ADMIN" -H "Content-Type: application/json" \
  -d "{\"items\":[{\"name\":\"${RUN}a\"},{\"name\":\"${RUN}a\",\"version\":1}]}"; then
  grep -q '"latest":true' /tmp/smoke-body.$$ && pass "search marks the latest version" \
    || fail "search content" "$(head -c 300 /tmp/smoke-body.$$)"
fi

# 8. D211: a create without a changelog answers 201 and stores 'Initial version.'.
if status 201 "create without changelog (D211)" -X POST "$API/vocabularies" \
  -H "Authorization: Bearer $ADMIN" \
  -F "name=${RUN}b" -F "description=smoke b" \
  -F "vocabularyFile=@/tmp/smoke-v1.$$.ttl;type=text/turtle"; then
  grep -q '"changelog":"Initial version."' /tmp/smoke-body.$$ \
    && pass "create without changelog stores Initial version." \
    || fail "create without changelog body" "$(head -c 200 /tmp/smoke-body.$$)"
fi

# 9. D214: deprecating the vocabulary deprecates its ACTIVE versions.
status 200 "deprecate vocabulary (D214)" -X PATCH "$API/vocabularies/${RUN}a" \
  -H "Authorization: Bearer $ADMIN" -H "Content-Type: application/json" \
  -d '{"status":"DEPRECATED"}'
status 200 "version 2 after vocabulary deprecation (D214)" \
  "$API/vocabularies/${RUN}a/versions/2" -H "Authorization: Bearer $ADMIN"
grep -q '"status":"DEPRECATED"' /tmp/smoke-body.$$ \
  && pass "version 2 is DEPRECATED with the vocabulary" \
  || fail "version 2 status" "$(head -c 200 /tmp/smoke-body.$$)"

# 10. D213: a new version of the DEPRECATED vocabulary activates it again.
printf '%s\n' '@prefix ex: <https://example.eu/smoke#> .
ex:Smoke a ex:Vocabulary .
ex:Smoke ex:version 3 .
' > /tmp/smoke-v3.$$.ttl
if status 201 "new version of deprecated vocabulary (D213)" \
  -X POST "$API/vocabularies/${RUN}a/versions" \
  -H "Authorization: Bearer $ADMIN" \
  -F "description=smoke 3" -F "changelog=third" \
  -F "vocabularyFile=@/tmp/smoke-v3.$$.ttl;type=text/turtle"; then
  status 200 "vocabulary after new version (D213)" "$API/vocabularies/${RUN}a" \
    -H "Authorization: Bearer $ADMIN"
  grep -q '"status":"ACTIVE"' /tmp/smoke-body.$$ \
    && pass "vocabulary is ACTIVE again after the new version" \
    || fail "vocabulary status after new version" "$(head -c 200 /tmp/smoke-body.$$)"
fi

# 11. D212: a reference to a deprecated version is a blocking validation error.
printf '%s\n' "@prefix ex: <https://example.eu/smoke#> .
@prefix t: <https://authority.example/vocabulary-manager/content/${RUN}a/versions/2#> .
ex:Ref a ex:Thing .
ex:Ref t:p ex:O .
" > /tmp/smoke-ref.$$.ttl
if status 400 "deprecated reference blocks (D212)" -X POST "$API/vocabularies" \
  -H "Authorization: Bearer $ADMIN" \
  -F "name=${RUN}c" -F "description=smoke c" -F "changelog=initial" \
  -F "vocabularyFile=@/tmp/smoke-ref.$$.ttl;type=text/turtle"; then
  grep -q "is deprecated" /tmp/smoke-body.$$ \
    && pass "deprecated reference gives the D47 issue" \
    || fail "deprecated reference issue" "$(head -c 300 /tmp/smoke-body.$$)"
fi

rm -f /tmp/smoke-v1.$$.ttl /tmp/smoke-v2.$$.ttl /tmp/smoke-v3.$$.ttl \
  /tmp/smoke-ref.$$.ttl /tmp/smoke-body.$$ /tmp/smoke-err.$$

if [ "$FAILURES" -eq 0 ]; then
  echo "SMOKE OK"
  exit 0
fi
echo "SMOKE FAILED: $FAILURES check(s)"
exit 1
