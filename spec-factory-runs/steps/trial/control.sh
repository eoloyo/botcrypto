#!/usr/bin/env bash
# The control run of the BP02B trial, on a machine of its own: everything as in run visteps1, only WITHOUT the step sheets.
#   bash control.sh [run-name]              prepare and run; log /root/vm/<run>.log, ends with "control: done" or "control: STOPPED"
#   bash control.sh [run-name] <step>       resume from a step (load, verify, ...)
# Needs: git, python3 with yaml, npm, java 21, mvn, trivy, docker, uv. The judge's suite is not used here, on purpose.
set -uo pipefail
N="${1:-visctl1}"; FROM="${2:-}"; V=/root/vm; T="$(cd "$(dirname "$0")" && pwd)"; S="$(cd "$T/../.." && pwd)"; KIT=$S/opencode-runner; ROOT="$(cd "$S/.." && pwd)"
mkdir -p $V/runs $V/keep; cd $V; exec >> $V/$N.log 2>&1
stop() { echo "$(date -u +%T) control: STOPPED: $1"; exit 1; }
for c in git npm java mvn trivy dockerd uv; do command -v $c >/dev/null || stop "missing: $c"; done
if [ ! -d sail ]; then
  git clone -q https://github.com/barrynauta/sail sail && git -C sail checkout -qb opencode-runner 008469f || stop "engine"
  git -C sail -c user.name=run -c user.email=run@example.invalid am -q "$KIT"/sail-{opencode-runner,parallel-runs,machine-notes,test-checks-mini-swe,vibe}.patch || stop "patches"
fi
if [ ! -d project ]; then
  git clone -q --filter=blob:none --no-checkout https://github.com/barrynauta/simpl-local project && git -C project sparse-checkout set simpl-spec-factory && git -C project checkout -q c8497c30 || stop "project"
  sed -i '/^runs:/d' project/simpl-spec-factory/project.yaml; echo "runs: $V/runs" >> project/simpl-spec-factory/project.yaml
fi
[ -x oc/node_modules/.bin/opencode ] || npm install --silent --prefix oc opencode-ai@1.19.6 || stop "opencode"
export PATH=/root/.local/bin:$PATH
command -v schemathesis >/dev/null || uv tool install -q schemathesis || stop "schemathesis"
[ "$(vibe --version 2>/dev/null)" = "vibe 3.2.4" ] || uv tool install -q --force mistral-vibe==3.2.4 || stop "vibe"
if ! docker info >/dev/null 2>&1; then
  rm -f /var/run/docker.pid /var/run/docker.sock /run/containerd/containerd.sock*; setsid nohup dockerd >$V/dockerd.log 2>&1 </dev/null &
  for _ in $(seq 60); do docker info >/dev/null 2>&1 && break; sleep 1; done; docker info >/dev/null 2>&1 || stop "docker"
fi
pgrep -f "ollama-guard.py.*--port 11435" >/dev/null || setsid nohup python3 "$S/harness/ollama-guard.py" --port 11435 --parallel 1 --no-trace --log $V/ollama-guard.log >/dev/null 2>&1 </dev/null &
export VIBE=/root/.local/bin/vibe OTHER=ollama-cloud/glm-5.3-flash@high WEEK_LIMIT=20 SPEC_FACTORY_PROJECT=$V/project/simpl-spec-factory NODE_EXTRA_CA_CERTS=${NODE_EXTRA_CA_CERTS:-/root/.ccr/ca-bundle.crt}
export NO_PROXY="localhost,127.0.0.1,::1${NO_PROXY:+,$NO_PROXY}" no_proxy="localhost,127.0.0.1,::1${no_proxy:+,$no_proxy}"
export HIDE="$ROOT:/root/.claude:/tmp/claude-0:/root/.cache/ollama-agent:$V/project/.git:$V/keep:$V/$N.log"
cp $KIT/run/machine-notes.md notes-$N.md   # the only difference in the instructions: no point about step sheets
echo '5. Disk space is short. Watch `df -h /`, stay above 2 GB, and do not pull more base images than you need.' >> notes-$N.md
python3 $KIT/run/agents.py mistral $V/oc/node_modules/.bin/opencode $V/notes-$N.md > agents-$N.yaml || stop "agents file"
D=$V/runs/simpl-open-vocabulary-manager-$N; RUN="python3 $V/sail/pipeline/run.py vocabulary-manager $N --agents $V/agents-$N.yaml --pause-after none"
cd $SPEC_FACTORY_PROJECT
if [ -z "$FROM" ]; then
  [ -e $D ] && stop "$D exists; resume with a step"
  $RUN --only prepare || stop "prepare"
  rm -rf $D/tests/work; python3 $T/prepare-tests.py $S/runs-opencode/msds1/tests/work $D/tests/work | tee $V/keep/suite.txt
  grep -q "lock $(cat $T/suite.lock)" $V/keep/suite.txt || stop "not the suite of the trial"
  python3 - $V $N <<'P' || stop "seal"
import datetime, json, sys
v, n = sys.argv[1:]; sys.path.insert(0, f"{v}/sail/pipeline"); import run as R
r = R.Run("vocabulary-manager", n, False, f"{v}/agents-{n}.yaml"); p = r.dir / "RUN.json"; st = json.loads(p.read_text())
st["benchmark"] = {"contender": "mistral-5-flash through Vibe, input not sorted (control)", "tests_from": "msds1, plus 3 scenarios", "role": "write_code",
                   "started": datetime.datetime.now().isoformat(timespec="minutes")}
st.setdefault("steps", {}).setdefault("write", {})["write_tests"] = {"model": "taken over", "from_reference": "msds1", "is_error": False}
p.write_text(json.dumps(st, indent=1, ensure_ascii=False) + "\n"); r.seal("control: suite given", reason="the locked suite of the trial")
P
  FROM=write
fi
setsid nohup python3 $KIT/run/limits.py $$ $V >> $V/$N.limits.log 2>&1 </dev/null &
L=$V/$N.log; start=$(wc -l < $L)
( until tail -n +$((start + 1)) $L | grep -q '^fix:'; do sleep 2; kill -0 $$ 2>/dev/null || exit; done   # the first version, before the repair round
  [ -e $V/keep/$N-before ] || { mkdir $V/keep/$N-before; tar cf - -C $D/build/work --exclude=node_modules --exclude=target . | tar xf - -C $V/keep/$N-before; echo "first version kept"; } ) &
$RUN --from $FROM; rc=$?
if [ $rc != 0 ]; then
  tail -n +$((start + 1)) $L | grep -q 'step load failed' || stop "exit $rc, see above"
  $RUN --only verify,design,report,export || stop "the steps after load"   # the suite's own load test has a known mistake in its second part
fi
echo "$(date -u +%T) control: done"
