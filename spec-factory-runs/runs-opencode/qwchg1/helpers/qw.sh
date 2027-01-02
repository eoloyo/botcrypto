#!/bin/bash
# change 1 once more, now by Qwen3.8 Flash through OpenCode: run qwchg1, same start, tests and words as Mistral's vischg1, prepared from visteps1 by the engine's baseline.py.
#   qw.sh tests   seal the changed suite and run it on the unchanged build    qw.sh change   the code writer, then every check
cd /root/vm; . ./msds1.env; unset MINI TRUST; N=qwchg1; CK=/root/vm/keep; K=/home/user/botcrypto/spec-factory-runs/opencode-runner
export WEEK_LIMIT=20 VIBE=/root/.local/bin/vibe OTHER=ollama-cloud/glm-5.3-flash@high SPEC_FACTORY_PROJECT=/root/vm/project2/simpl-spec-factory NODE_EXTRA_CA_CERTS=${NODE_EXTRA_CA_CERTS:-/root/.ccr/ca-bundle.crt}
export NO_PROXY="localhost,127.0.0.1,::1${NO_PROXY:+,$NO_PROXY}" no_proxy="localhost,127.0.0.1,::1${no_proxy:+,$no_proxy}"
W=/root/vm/runs/simpl-open-vocabulary-manager-$N/build/work; P=vm-factory-run14-msds1; V=/var/lib/docker/volumes/${P}_fuseki-data/_data
if ! docker info >/dev/null 2>&1; then rm -f /var/run/docker.pid /var/run/docker.sock /run/containerd/containerd.sock*; setsid nohup dockerd >dockerd.log 2>&1 </dev/null &
for _ in $(seq 60); do docker info >/dev/null 2>&1 && break; sleep 1; done; fi
docker info >/dev/null 2>&1 || { echo "no docker"; echo "chg: STOPPED"; exit 1; }
pgrep -f "ollama-guard.py.*--port 11435" >/dev/null || setsid nohup python3 $K/../harness/ollama-guard.py --port 11435 --parallel 2 --no-trace --log /root/vm/ollama-guard.log >/dev/null 2>&1 </dev/null &
pgrep -f janitor.sh >/dev/null || setsid nohup bash /root/vm/janitor.sh >> /root/vm/janitor.log 2>&1 </dev/null &
export HIDE="$HIDE:$PROJECT/.git:/root/.cache/ollama-agent:$(ls -d /root/vm/*.sh /root/vm/*.py /root/vm/*.log /root/vm/*.yaml /root/vm/keep /root/vm/visctl1 /root/vm/runs/simpl-open-vocabulary-manager-msds1 /root/vm/runs/simpl-open-vocabulary-manager-visteps1 /root/vm/runs/simpl-open-vocabulary-manager-vischg1 /root/vm/runs/simpl-open-vocabulary-manager-vischg2 /root/vm/octry /root/vm/limits-* /root/vm/project2/simpl-spec-factory/components/vocabulary-manager/runs | grep -v "$N" | paste -sd:)"
python3 $K/run/agents.py mistral /usr/local/bin/oc-hidden /root/vm/trial-notes.md > agents-$N.yaml || exit 1
python3 $CK/qw-agents.py agents-$N.yaml || exit 1
mkdir -p limits-$N; setsid nohup python3 $K/run/limits.py $$ /root/vm/limits-$N >> $N.limits.log 2>&1 </dev/null &
run() { (cd $SPEC_FACTORY_PROJECT && python3 $SAIL/pipeline/run.py vocabulary-manager $N --agents /root/vm/agents-$N.yaml --pause-after none --only $1 "${@:2}"); echo "$(date -u +%T) $1: exit $?"; }
fresh() { (cd $W && docker compose -p $P --profile store-down down -v --remove-orphans; bash stack.sh up) 2>&1 | tail -1; }
if [ "$1" = tests ]; then fresh; run stack --reseal "change 1: the owner's four choices V2, V3, V7 and V8, approved on 30 December 2026"; run suite; run ui; echo "$(date -u +%T) chg-tests: done"; exit; fi
fresh; docker image prune -f | tail -1; docker builder prune -af | tail -1
bash $CK/qw-plan.sh $$ > $CK/qw-plan.log 2>&1 & pl=$!
(cd $SPEC_FACTORY_PROJECT && python3 $CK/qw.py) || { echo "$(date -u +%T) chg: STOPPED"; kill $pl; exit 1; }
kill $pl
run rerun; run store_down; run scans; run fuzz; fresh
( while sleep 4; do s=$(timeout 20 du -sm $V 2>/dev/null | cut -f1); [ "${s:-0}" -gt 1500 ] && echo "$s MB: $(bash $CK/compact.sh $W 2>&1 | tail -1 | cut -c1-90) -> $(du -sm $V | cut -f1) MB"; done ) > $CK/compactor-qw.log 2>&1 & c=$!
run load; kill $c
run verify,design,report,export
unset NO_PROXY no_proxy; bash $CK/judge-any.sh $N $W; export NO_PROXY=localhost,127.0.0.1,::1 no_proxy=localhost,127.0.0.1,::1
python3 $CK/heldload-qw.py | grep -v locust
for i in 1 2; do a=$(du -sm $V | cut -f1); out=$(cd /root/vm/judge-msds1/$N/work && bash scripts/compact.sh 2>&1 | tail -1 | cut -c1-120); echo "own clean-up $i: $a -> $(du -sm $V | cut -f1) MB, copies: $(ls $V/tdb2 | grep -c Data), $out"; done
(cd /root/vm/judge-msds1/$N/work && docker compose -p $P --profile store-down down -v) 2>&1 | tail -1
echo "$(date -u +%T) chg: done"
