#!/bin/bash
# the outdated scenario of change 2 corrected: seal again and run the tests, the verdict and the report on the unchanged build of vischg2
cd /root/vm; . ./msds1.env; unset MINI TRUST; N=vischg2; CK=/root/vm/keep; K=/home/user/botcrypto/spec-factory-runs/opencode-runner
export WEEK_LIMIT=20 VIBE=/root/.local/bin/vibe OTHER=ollama-cloud/glm-5.3-flash@high SPEC_FACTORY_PROJECT=/root/vm/project2/simpl-spec-factory NODE_EXTRA_CA_CERTS=${NODE_EXTRA_CA_CERTS:-/root/.ccr/ca-bundle.crt}
export NO_PROXY="localhost,127.0.0.1,::1${NO_PROXY:+,$NO_PROXY}" no_proxy="localhost,127.0.0.1,::1${no_proxy:+,$no_proxy}"
W=/root/vm/runs/simpl-open-vocabulary-manager-$N/build/work; P=vm-factory-run14-msds1; V=/var/lib/docker/volumes/${P}_fuseki-data/_data
if ! docker info >/dev/null 2>&1; then rm -f /var/run/docker.pid /var/run/docker.sock /run/containerd/containerd.sock*; setsid nohup dockerd >dockerd.log 2>&1 </dev/null &
for _ in $(seq 60); do docker info >/dev/null 2>&1 && break; sleep 1; done; fi
docker info >/dev/null 2>&1 || { echo "no docker"; echo "chg: STOPPED"; exit 1; }
pgrep -f "ollama-guard.py.*--port 11435" >/dev/null || setsid nohup python3 $K/../harness/ollama-guard.py --port 11435 --parallel 2 --no-trace --log /root/vm/ollama-guard.log >/dev/null 2>&1 </dev/null &
pgrep -f janitor.sh >/dev/null || setsid nohup bash /root/vm/janitor.sh >> /root/vm/janitor.log 2>&1 </dev/null &
export HIDE="$HIDE:$PROJECT/.git:/root/.cache/ollama-agent:$(ls -d /root/vm/*.sh /root/vm/*.py /root/vm/*.log /root/vm/*.yaml /root/vm/keep /root/vm/visctl1 /root/vm/runs/simpl-open-vocabulary-manager-msds1 /root/vm/runs/simpl-open-vocabulary-manager-visteps1 /root/vm/runs/simpl-open-vocabulary-manager-vischg1 | grep -v "$N" | paste -sd:)"
python3 $K/run/agents.py mistral /root/vm/oc/node_modules/.bin/opencode /root/vm/trial-notes.md > agents-$N.yaml || exit 1
mkdir -p limits-$N; setsid nohup python3 $K/run/limits.py $$ /root/vm/limits-$N >> $N.limits.log 2>&1 </dev/null &
run() { (cd $SPEC_FACTORY_PROJECT && python3 $SAIL/pipeline/run.py vocabulary-manager $N --agents /root/vm/agents-$N.yaml --pause-after none --only $1 "${@:2}"); echo "$(date -u +%T) $1: exit $?"; }
fresh() { (cd $W && docker compose -p $P --profile store-down down -v --remove-orphans; bash stack.sh up) 2>&1 | tail -1; }
sha() { (cd $W && find . -type f -not -path '*/node_modules/*' -not -path '*/target/*' -not -path './.run/*' -not -path '*/dist/*' | sort | xargs -d '\n' sha256sum | sha256sum); }
sha; fresh; run suite; run ui; run rerun; run store_down; run verify,report,export; sha
(cd $W && docker compose -p $P --profile store-down down -v) 2>&1 | tail -1
echo "$(date -u +%T) chg-test: done"
