#!/bin/bash
# BP02B trial run. Resume: bash trial.sh <step>
N=visteps1; cd /root/vm; . ./msds1.env; unset MINI TRUST
export WEEK_LIMIT=20 SPEC_FACTORY_PROJECT=/root/vm/project2/simpl-spec-factory NODE_EXTRA_CA_CERTS=${NODE_EXTRA_CA_CERTS:-/root/.ccr/ca-bundle.crt}
export NO_PROXY="localhost,127.0.0.1,::1${NO_PROXY:+,$NO_PROXY}" no_proxy="localhost,127.0.0.1,::1${no_proxy:+,$no_proxy}"
K=/home/user/botcrypto/spec-factory-runs/opencode-runner
docker info >/dev/null 2>&1 || { echo "no docker"; exit 1; }
echo $$ > $N.pid; mkdir -p limits-$N; setsid nohup python3 $K/run/limits.py $$ /root/vm/limits-$N >> $N.limits.log 2>&1 </dev/null &
cd $SPEC_FACTORY_PROJECT; python3 $SAIL/pipeline/run.py vocabulary-manager $N --agents /root/vm/agents-$N.yaml --pause-after none --from ${1:-write}
echo "$(date -u +%T) trial: exit $?"
