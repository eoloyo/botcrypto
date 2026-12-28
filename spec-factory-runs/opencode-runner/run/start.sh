#!/usr/bin/env bash
# Run the Vocabulary Manager through the factory with OpenCode, on a machine of its own or next to another run.
#   bash start.sh deepseek|mistral <run-name> [--from STEP]
# Safe to repeat: it installs only what is missing. Everything goes into /root/vm (no git repository, as the runner asks).
# Needs: git, python3 with yaml, npm, java 21, mvn, trivy, docker, uv. Log: /root/vm/<run-name>.log
set -euo pipefail
who="${1:?deepseek or mistral}"; run="${2:?run name}"; shift 2
kit="$(cd "$(dirname "$0")/.." && pwd)"; V=/root/vm; mkdir -p $V/runs; cd $V
SAIL="${SAIL:-$V/sail}"; PROJECT="${PROJECT:-$V/project}"   # another copy of the engine or the project
for c in git npm java mvn trivy dockerd uv; do command -v $c >/dev/null || { echo "missing: $c"; exit 1; }; done
if [ ! -d sail ]; then
  git clone -q https://github.com/barrynauta/sail sail
  git -C sail checkout -qb opencode-runner 008469f
  git -C sail -c user.name=run -c user.email=run@example.invalid am -q "$kit"/sail-opencode-runner.patch "$kit"/sail-parallel-runs.patch "$kit"/sail-machine-notes.patch "$kit"/sail-test-checks-mini-swe.patch "$kit"/sail-vibe.patch
fi
if [ ! -d project ]; then
  git clone -q --filter=blob:none --no-checkout https://github.com/barrynauta/simpl-local project
  git -C project sparse-checkout set simpl-spec-factory; git -C project checkout -q c8497c30
  sed -i "s#^runs:.*#runs: $V/runs#" project/simpl-spec-factory/project.yaml
fi
[ -x oc/node_modules/.bin/opencode ] || npm install --silent --prefix oc opencode-ai@1.19.6
command -v schemathesis >/dev/null || uv tool install -q schemathesis
if ! docker info >/dev/null 2>&1; then
  rm -f /var/run/docker.pid /var/run/docker.sock /run/containerd/containerd.sock*
  setsid nohup dockerd >$V/dockerd.log 2>&1 </dev/null &
  for _ in $(seq 40); do docker info >/dev/null 2>&1 && break; sleep 1; done; docker info >/dev/null
fi
pgrep -f "ollama-guard.py.*--port 11435" >/dev/null || \
  setsid nohup python3 "$kit/../harness/ollama-guard.py" --port 11435 --parallel 1 --no-trace --log $V/ollama-guard.log >/dev/null 2>&1 </dev/null &
export HIDE="${HIDE:+$HIDE:}$PROJECT/.git"    # the project's history holds the tests of earlier runs
python3 "$kit/run/agents.py" "$who" $V/oc/node_modules/.bin/opencode "$kit/run/machine-notes.md" > $V/agents-$run.yaml
export SPEC_FACTORY_PROJECT=$PROJECT/simpl-spec-factory NODE_EXTRA_CA_CERTS="${NODE_EXTRA_CA_CERTS:-/root/.ccr/ca-bundle.crt}"
export NO_PROXY="localhost,127.0.0.1,::1${NO_PROXY:+,$NO_PROXY}" no_proxy="localhost,127.0.0.1,::1${no_proxy:+,$no_proxy}"
cd $SPEC_FACTORY_PROJECT
setsid nohup python3 $SAIL/pipeline/run.py vocabulary-manager "$run" --agents $V/agents-$run.yaml --pause-after none "$@" >>$V/$run.log 2>&1 </dev/null &
pid=$!; echo $pid > $V/$run.pid
setsid nohup python3 "$kit/run/limits.py" $pid $V >>$V/$run.limits.log 2>&1 </dev/null &
echo "started $run ($who writes the code), pid $pid, log $V/$run.log"
