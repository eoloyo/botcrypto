#!/usr/bin/env bash
# User, 18 Dec 2026: dynamic security scan (Schemathesis fuzz, ZAP API and UI) of the repaired Mistral 5 Flash build
# (mistral5fix1). It needs the factory stack (ports 8196/8193/4433), so it waits until no other Mistral run script is
# running. Its name contains "mistralapi-runs.sh", so monday-runs.sh waits for it. Uses no model.
S=/root/src/spec-factory-runs; R=$S/simpl-open-vocabulary-manager-mistral5fix1; W=$R/build/work
log() { echo "$(date -u '+%F %T') UTC $*" >> $S/mistralapi-runs.log; }
while pgrep -f 'mistralapi-runs.sh' | grep -vx "$$" | grep -q .; do sleep 300; done
python3 -c "import json,sys;sys.exit(0 if 'dynamic' in json.load(open('$R/judge-security.json')) and 'error' not in json.load(open('$R/judge-security.json'))['dynamic'] else 1)" 2>/dev/null && exit 0
log "mistral5fix1: dynamic security scan (stack up)"
docker compose -p vm-factory-run14 down -v --remove-orphans >/dev/null 2>&1
(cd $W && timeout 1200 bash stack.sh up) >> $S/m5-security-scan.log 2>&1
timeout 5400 python3 /root/bin/dyn-scan.py mistral5fix1 >> $S/m5-security-scan.log 2>&1
docker compose -p vm-factory-run14 down -v --remove-orphans >/dev/null 2>&1
log "mistral5fix1: dynamic security scan done"
