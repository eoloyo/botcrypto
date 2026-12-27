set -u; cd /root/vm/load-copy; T=/root/src/spec-factory-runs/simpl-open-vocabulary-manager-ocds1/tests/work
while pgrep -f "pipeline/run.py vocabulary-manager ocds1" >/dev/null; do sleep 5; done
export API_URL=http://localhost:18196/v1 TOKEN_URL=http://localhost:18193/realms/simpl/protocol/openid-connect/token TOKEN_CLIENT=vocabulary-tests NO_PROXY=localhost,127.0.0.1 no_proxy=localhost,127.0.0.1
date -u +%T; bash /root/vm/store.sh compact; echo "store $(bash /root/vm/store.sh size) MB"; sleep 20
( while sleep 5; do [ $(df --output=avail -m / | tail -1) -lt 1200 ] && { echo "DISK GUARD: stopped"; pkill -f load-copy-locust; pkill -f "locust -f load/locustfile.py"; }; done ) & G=$!
LOAD_MODE=throughput $T/.venv/bin/locust -f load/locustfile.py --headless --host $API_URL --users 30 --spawn-rate 30 --run-time 310 --stop-timeout 30 >t.log 2>&1; echo "throughput exit $? store $(bash /root/vm/store.sh size) MB"
LOAD_MODE=five-mb $T/.venv/bin/locust -f load/locustfile.py --headless --host $API_URL --users 4 --spawn-rate 4 --run-time 70 --stop-timeout 35 >f.log 2>&1; echo "five-mb exit $?"
kill $G; $T/.venv/bin/python load/merge_reports.py; date -u +%T; echo "load-copy: done"
