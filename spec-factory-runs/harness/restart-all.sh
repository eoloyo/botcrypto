#!/usr/bin/env bash
# Idempotent: after a container restart, bring back Docker, the guards and the queued runs. Starts only what is not running.
# Prints what it started (empty output = nothing was down). Does not restart runs the Mistral usage monitor stopped.
up() { pgrep -f "$1" >/dev/null; }
start() { echo "started: $*"; setsid nohup "$@" >/dev/null 2>&1 </dev/null & }
if ! docker info >/dev/null 2>&1; then
  pgrep -x dockerd >/dev/null || { rm -f /run/containerd/containerd.sock* /var/run/docker.sock /var/run/docker.pid; start dockerd; }
  for i in $(seq 60); do docker info >/dev/null 2>&1 && break; sleep 2; done
fi
up /root/bin/disk-guard.sh || start bash /root/bin/disk-guard.sh
up /root/bin/reasoning-saver.sh || start bash /root/bin/reasoning-saver.sh
up /root/bin/ollama-guard.py || start python3 /root/bin/ollama-guard.py
up /root/bin/mistral-api-monitor.py || start python3 /root/bin/mistral-api-monitor.py
stopped=$(python3 -c "import json;print(json.load(open('/root/src/spec-factory-runs/mistral-api-usage.json')).get('stopped') or '')" 2>/dev/null)
if [ -z "$stopped" ]; then
  up '^bash /root/bin/mistralapi-runs.sh' || { grep -q 'all done' /root/src/spec-factory-runs/mistralapi-runs.log || start bash /root/bin/mistralapi-runs.sh; sleep 2; }
  up /root/bin/m5fix-mistralapi-runs.sh || { [ -f /root/src/spec-factory-runs/simpl-open-vocabulary-manager-mistral5fix1/judge-dssuite1-tokenrefresh.json ] || start bash /root/bin/m5fix-mistralapi-runs.sh; sleep 2; }
  up /root/bin/medium-mistralapi-runs.sh || { [ -f /root/src/spec-factory-runs/simpl-open-vocabulary-manager-mediumapi1/judge-dssuite1-tokenrefresh.json ] || start bash /root/bin/medium-mistralapi-runs.sh; sleep 2; }
else echo "Mistral runs not restarted: the usage monitor stopped them ($stopped)"; fi
up /root/bin/monday-runs.sh || { [ -f /root/src/spec-factory-runs/simpl-open-vocabulary-manager-dsflash1214/judge-dssuite1-tokenrefresh.json ] || start bash /root/bin/monday-runs.sh; }
