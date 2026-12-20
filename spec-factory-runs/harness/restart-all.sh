#!/usr/bin/env bash
# Idempotent: after a container restart, bring back Docker, the guards and the queued runs. Starts only what is not running.
# Prints what it started (empty output = nothing was down). Does not restart runs the Mistral usage monitor stopped.
up() { pgrep -f "$1" >/dev/null; }
start() { echo "started: $*"; setsid nohup "$@" >/dev/null 2>&1 </dev/null & }
if ! docker info >/dev/null 2>&1; then
  pgrep -x dockerd >/dev/null || { rm -f /run/containerd/containerd.sock* /var/run/docker.sock /var/run/docker.pid; start dockerd; }
  for _i in $(seq 1 24); do docker info >/dev/null 2>&1 && break; sleep 5; done   # the run sequencers stop themselves if Docker is not up yet
  for i in $(seq 60); do docker info >/dev/null 2>&1 && break; sleep 2; done
fi
up /root/bin/disk-guard.sh || start bash /root/bin/disk-guard.sh
up /root/bin/reasoning-saver.sh || start bash /root/bin/reasoning-saver.sh
up /root/bin/ollama-guard.py || start python3 /root/bin/ollama-guard.py
up /root/bin/mistral-api-monitor.py || start python3 /root/bin/mistral-api-monitor.py
stopped=$(python3 -c "import json;print(json.load(open('/root/src/spec-factory-runs/mistral-api-usage.json')).get('stopped') or '')" 2>/dev/null)
if [ -z "$stopped" ]; then
  up '^bash /root/bin/mistralapi-runs.sh' || grep -q 'all done' /root/src/spec-factory-runs/mistralapi-runs.log || { start bash /root/bin/mistralapi-runs.sh; sleep 2; }   # runs fix1, m5fix, fix2, medium in turn
  up /root/bin/fix2judge.sh || grep -q 'mistralfix2: judged' /root/src/spec-factory-runs/mistralapi-runs.log || { start bash /root/bin/fix2judge.sh /root/bin/medium-mistralapi-runs.sh; sleep 2; }   # re-judge after the 23:27 restart; holds Nano back
  up /root/bin/nano6-mistralapi-runs.sh || grep -q 'nano6: all done' /root/src/spec-factory-runs/mistralapi-runs.log || { start bash /root/bin/nano6-mistralapi-runs.sh; sleep 2; }   # user 19 Dec: six Nano follow-ups
  up /root/bin/nanostaged-retry-mistralapi-runs.sh || grep -q 'nanostaged1 retry: done' /root/src/spec-factory-runs/mistralapi-runs.log || { start bash /root/bin/nanostaged-retry-mistralapi-runs.sh; sleep 2; }   # nanostaged1 after the prepare fix
  up /root/bin/nanomedium-mistralapi-runs.sh || grep -q 'nanomedium1: all done' /root/src/spec-factory-runs/mistralapi-runs.log || { start bash /root/bin/nanomedium-mistralapi-runs.sh; sleep 2; }   # user 19 Dec: Nano build at medium effort
  up /root/bin/nanoeffort-mistralapi-runs.sh || grep -q "nanoeffort: all done" /root/src/spec-factory-runs/mistralapi-runs.log || { start bash /root/bin/nanoeffort-mistralapi-runs.sh; sleep 2; }   # user 20 Dec: Nano at low, then max
  up /root/bin/harness3-mistralapi-runs.sh || grep -q 'harness3: all done' /root/src/spec-factory-runs/mistralapi-runs.log || { start bash /root/bin/harness3-mistralapi-runs.sh; sleep 2; }   # user 19 Dec: OpenHands, then Freehand (Flash, Nano)
  up /root/bin/nano-mistralapi-runs.sh || [ -f /root/src/spec-factory-runs/simpl-open-vocabulary-manager-nanoapi1/judge-dssuite1-tokenrefresh.json ] || { start bash /root/bin/nano-mistralapi-runs.sh; sleep 2; }   # waits for the sequence
  up /root/bin/nanofix-mistralapi-runs.sh || [ -f /root/src/spec-factory-runs/simpl-open-vocabulary-manager-nanofix1/judge-dssuite1-tokenrefresh.json ] || grep -q 'nanofix1: no DeepSeek' /root/src/spec-factory-runs/mistralapi-runs.log || { start bash /root/bin/nanofix-mistralapi-runs.sh; sleep 2; }   # waits for the Nano build
  up /root/bin/m5dyn-mistralapi-runs.sh || grep -q 'mistral5fix1: dynamic security scan done' /root/src/spec-factory-runs/mistralapi-runs.log || { start bash /root/bin/m5dyn-mistralapi-runs.sh; sleep 2; }   # waits for all Mistral runs
else echo "Mistral runs not restarted: the usage monitor stopped them ($stopped)"; fi
up /root/bin/monday-runs.sh || { [ -f /root/src/spec-factory-runs/simpl-open-vocabulary-manager-dsflash1214/judge-dssuite1-tokenrefresh.json ] || start bash /root/bin/monday-runs.sh; }
