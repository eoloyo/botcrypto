#!/usr/bin/env bash
# One build: prepare (security-rescan/scripts/rescan-prep.sh), `stack.sh up`, wait for the API and a token, run the
# conformance tester, then take the stack down with its volumes and remove its images (same teardown as
# rescan-stack.sh). Builds unpacked in /root/scan/builds as in the security rescan. Logs in /root/scan/logs.
# Usage: run-build.sh RUN [realm]      (KEEP_UP=1 leaves the stack running)
set -uo pipefail
RUN=$1; REALM=${2:-simpl}
HERE="$(cd "$(dirname "$0")" && pwd)"
RESCAN="$HERE/../../security-rescan/scripts"
OUT="$HERE/../results/$RUN.json"
W=/root/scan/builds/simpl-open-vocabulary-manager-$RUN/build/work
LOG=/root/scan/logs; mkdir -p "$LOG" "$HERE/../results"
TOKEN_URL="http://localhost:8193/realms/$REALM/protocol/openid-connect/token"
API=${API:-http://localhost:8196/v1}

fail() {  # record why the stack did not start
  python3 -I - "$RUN" "$1" "$LOG/$RUN-up.log" "$OUT" <<'EOF'
import json, sys
run, msg, logf, out = sys.argv[1:5]
tail = open(logf, errors="replace").read()[-3000:]
json.dump({"build": run, "stack": {"started": False, "reason": msg, "log_tail": tail}}, open(out, "w"), indent=1)
EOF
}

teardown() {
  [ "${KEEP_UP:-0}" = 1 ] && return
  bash "$RESCAN/rescan-stack.sh" "$RUN" teardown
}

echo "=== $RUN $(date -u +%H:%M)"
bash "$RESCAN/rescan-prep.sh" "$RUN" 2>&1 | tee "$LOG/$RUN-prep.log"
cd "$W" || exit 1
if [ "$RUN" = mistral1 ]; then  # its Fuseki runs as uid 1000 on a new root-owned volume: TDB2 "Permission denied"
  sed -i 's|^  fuseki: {network_mode: "service:netns"}$|  fuseki: {network_mode: "service:netns", user: "0"}|' docker-compose.override.yml
  echo "fuseki runs as root (volume fuseki-data is root-owned)" | tee -a "$LOG/$RUN-prep.log"
fi
t0=$(date +%s)
timeout 3000 bash stack.sh up >"$LOG/$RUN-up.log" 2>&1; rc=$?
echo "stack.sh up exit $rc after $(( $(date +%s) - t0 ))s"
ok=0; lst=
for i in $(seq 1 60); do
  code=$(curl -s -o /dev/null -w '%{http_code}' --noproxy '*' "$API/health" || true)
  tok=$(curl -s -o /dev/null -w '%{http_code}' --noproxy '*' -d grant_type=password -d client_id=vocabulary-tests \
        -d username=ga-admin -d 'password=Password1!' "$TOKEN_URL" || true)
  if [ "$code" = 200 ] && [ "$tok" = 200 ]; then  # and the store answers: an authenticated list gives 200
    at=$(curl -s --noproxy '*' -d grant_type=password -d client_id=vocabulary-tests -d username=ga-admin \
         -d 'password=Password1!' "$TOKEN_URL" | python3 -c 'import json,sys; print(json.load(sys.stdin)["access_token"])')
    lst=$(curl -s -o /dev/null -w '%{http_code}' --noproxy '*' -H "Authorization: Bearer $at" -H 'Accept: application/json' "$API/vocabularies" || true)
    [ "$lst" = 200 ] && { ok=1; break; }
  fi
  sleep 5
done
if [ $ok = 0 ]; then
  echo "not ready (health $code, token $tok)"
  { docker ps -a; for c in $(docker ps -aq); do echo "--- logs $(docker inspect -f '{{.Name}}' "$c")"; docker logs --tail 40 "$c" 2>&1; done; } >>"$LOG/$RUN-up.log"
  fail "stack.sh up exit $rc; API /health $code, token endpoint $tok, GET /vocabularies ${lst:-not tried} after 5 minutes"
  teardown; exit 1
fi
NO_PROXY='*' no_proxy='*' python3 -I "$HERE/conformance.py" --sequences "${SEQ:-40}" --length "${LEN:-25}" --seed 1 \
  --api "$API" --token-url "$TOKEN_URL" --out "$OUT" 2>&1 | tee "$LOG/$RUN-conf.log"
python3 -I - "$RUN" "$rc" "$(( $(date +%s) - t0 ))" "$OUT" <<'EOF'
import json, sys
run, rc, secs, out = sys.argv[1:5]
d = json.load(open(out))
d = {"build": run, "stack": {"started": True, "stack_up_exit": int(rc), "seconds": int(secs)}, **d}
json.dump(d, open(out, "w"), indent=1)
EOF
teardown
echo "=== $RUN done $(date -u +%H:%M)"
