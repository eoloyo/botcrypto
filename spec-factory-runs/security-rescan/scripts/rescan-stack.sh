#!/usr/bin/env bash
# One build: prepare, `stack.sh up`, wait for the API, Schemathesis + ZAP (rescan-dynamic.py), take the stack down,
# remove its volumes and images. Logs in /root/scan/logs/<run>-*.log. Usage: rescan-stack.sh RUN [max-schemathesis-seconds]
set -uo pipefail
RUN=$1; MAXT=${2:-600}; [ "$MAXT" = teardown ] && MAXT=600
HERE="$(cd "$(dirname "$0")" && pwd)"
W=/root/scan/builds/simpl-open-vocabulary-manager-$RUN/build/work
LOG=/root/scan/logs; mkdir -p "$LOG"
KEEP='zaproxy/zap-stable|quay.io/keycloak/keycloak|^maven:|^node:|^eclipse-temurin:|^nginx:|^alpine:'

note_error() {  # record a stack error in results/<run>.json
  python3 -I - "$RUN" "$1" "$2" <<'EOF'
import sys; sys.path.insert(0, "/home/user/botcrypto/spec-factory-runs/security-rescan/scripts")
from rescan_common import load, save
run, msg, logf = sys.argv[1:4]
d = load(run)
tail = open(logf, errors="replace").read()[-3000:] if logf else ""
d["errors"] = [e for e in d["errors"] if not e.startswith("stack")] + [f"stack: {msg}"]
d["stack"] = {"started": False, "reason": msg, "log_tail": tail}
for k in ("schemathesis", "zap_api", "zap_ui"):
    d[k] = {"skipped": "stack did not start"}
save(run, d)
EOF
}

teardown() {
  cd "$W" || return
  timeout 300 bash stack.sh down >>"$LOG/$RUN-down.log" 2>&1
  for p in $(docker compose ls -aq 2>/dev/null); do docker compose -p "$p" down -v --remove-orphans >>"$LOG/$RUN-down.log" 2>&1; done
  docker ps -aq | xargs -r docker rm -f >/dev/null 2>&1
  docker volume prune -af >/dev/null 2>&1
  docker images --format '{{.Repository}}:{{.Tag}} {{.ID}}' | grep -Ev "$KEEP" | awk '{print $2}' | sort -u | xargs -r docker rmi -f >/dev/null 2>&1
  docker image prune -f >/dev/null 2>&1
  docker builder prune -af --keep-storage 8gb >/dev/null 2>&1 || docker builder prune -af >/dev/null 2>&1
  df -h / | tail -1
}

if [ "${2:-}" = teardown ]; then teardown; exit 0; fi
echo "=== $RUN $(date -u +%H:%M)"
bash "$HERE/rescan-prep.sh" "$RUN" 2>&1 | tee "$LOG/$RUN-prep.log"
cd "$W"
t0=$(date +%s)
timeout 3000 bash stack.sh up >"$LOG/$RUN-up.log" 2>&1; rc=$?
echo "stack.sh up exit $rc after $(( $(date +%s) - t0 ))s"
ok=0
for i in $(seq 1 60); do
  code=$(curl -s -o /dev/null -w '%{http_code}' --noproxy '*' http://127.0.0.1:8196/v1/health || true)
  [ "$code" = 200 ] && { ok=1; break; }
  sleep 5
done
if [ $ok = 0 ]; then
  echo "API not healthy (last HTTP code $code)"
  docker compose ls -a >>"$LOG/$RUN-up.log" 2>&1; docker ps -a >>"$LOG/$RUN-up.log" 2>&1
  for c in $(docker ps -aq); do echo "--- logs $(docker inspect -f '{{.Name}}' $c)"; docker logs --tail 40 "$c" 2>&1; done >>"$LOG/$RUN-up.log"
  note_error "stack.sh up exit $rc; API /v1/health not 200 (last $code)" "$LOG/$RUN-up.log"
  [ "${KEEP_UP:-0}" = 1 ] || teardown
  exit 1
fi
python3 -I - "$RUN" "$rc" "$(( $(date +%s) - t0 ))" <<'EOF'
import sys; sys.path.insert(0, "/home/user/botcrypto/spec-factory-runs/security-rescan/scripts")
from rescan_common import load, save
run, rc, secs = sys.argv[1:4]
d = load(run); d["errors"] = [e for e in d["errors"] if not e.startswith("stack")]
d["stack"] = {"started": True, "stack_up_exit": int(rc), "seconds_to_start": int(secs)}
save(run, d)
EOF
python3 -I "$HERE/rescan-dynamic.py" "$RUN" "$MAXT" 2>&1 | tee "$LOG/$RUN-dyn.log"
[ "${KEEP_UP:-0}" = 1 ] || teardown
echo "=== $RUN done $(date -u +%H:%M)"
