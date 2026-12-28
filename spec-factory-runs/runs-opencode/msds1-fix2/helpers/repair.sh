#!/bin/bash
# the repair round, then the engine's own steps after it. $1=rest: skip the repair itself
cd /root/vm; . ./msds1.env; export WEEK_LIMIT=20 VIBE=/root/.local/bin/vibe OTHER=ollama-cloud/glm-5.3-flash@high SPEC_FACTORY_PROJECT=/root/vm/project2/simpl-spec-factory NODE_EXTRA_CA_CERTS=${NODE_EXTRA_CA_CERTS:-/root/.ccr/ca-bundle.crt}
export NO_PROXY="localhost,127.0.0.1,::1${NO_PROXY:+,$NO_PROXY}" no_proxy="localhost,127.0.0.1,::1${no_proxy:+,$no_proxy}"
K=/home/user/botcrypto/spec-factory-runs/opencode-runner
if ! docker info >/dev/null 2>&1; then rm -f /var/run/docker.pid /var/run/docker.sock /run/containerd/containerd.sock*; setsid nohup dockerd >dockerd.log 2>&1 </dev/null &
for _ in $(seq 60); do docker info >/dev/null 2>&1 && break; sleep 1; done; fi
docker info >/dev/null 2>&1 || { echo "no docker"; exit 1; }
pgrep -f "ollama-guard.py.*--port 11435" >/dev/null || setsid nohup python3 $K/../harness/ollama-guard.py --port 11435 --parallel 2 --no-trace --log /root/vm/ollama-guard.log >/dev/null 2>&1 </dev/null &
pgrep -f janitor.sh >/dev/null || setsid nohup bash /root/vm/janitor.sh >> /root/vm/janitor.log 2>&1 </dev/null &
export HIDE="$HIDE:$PROJECT/.git:/root/.cache/ollama-agent:/root/vm/keep:/root/vm/agents-msds1.yaml:/root/vm/msds1.log:/root/vm/repair-mistral.py:/root/vm/repair.log:/root/vm/heldload3.log:/root/vm/heldload3.py"
python3 $K/run/agents.py mistral /root/vm/oc/node_modules/.bin/opencode $K/run/machine-notes.md > agents-msds1.yaml || exit 1
setsid nohup python3 $K/run/limits.py $$ /root/vm >> msds1.limits.log 2>&1 </dev/null &
run() { (cd $SPEC_FACTORY_PROJECT && python3 $SAIL/pipeline/run.py vocabulary-manager msds1 --agents /root/vm/agents-msds1.yaml --pause-after none --only $1); echo "$(date -u +%T) $1: exit $?"; }
if [ "${1:-}" != rest ]; then
  (cd runs/simpl-open-vocabulary-manager-msds1/build/work && docker compose -p vm-factory-run14-msds1 -f compose.yaml down -v --remove-orphans) 2>&1 | tail -1
  (cd $SPEC_FACTORY_PROJECT && python3 /root/vm/repair-mistral.py) || { echo "$(date -u +%T) repair stopped"; exit 1; }
fi
run rerun; run store_down; run scans; run fuzz
(cd runs/simpl-open-vocabulary-manager-msds1/build/work && docker compose -p vm-factory-run14-msds1 -f compose.yaml down -v; bash stack.sh up) 2>&1 | tail -1
(sleep 3; bash /root/vm/compactor.sh >> /root/vm/compactor2.log 2>&1) & run load
run verify,design,report,export
echo "$(date -u +%T) repair: finished"
