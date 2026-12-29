#!/bin/bash
# control run visctl1: hidden suite on the end version and on the first version, hidden load test on the end version
K=/root/vm/keep; S=/root/vm/visctl1; P=vm-factory-run14-visctl1; J=/root/vm/judge-msds1
until grep -qE 'repair3: (done|STOPPED)' $K/repair3.log; do sleep 5; done
bash $K/judge-ctl.sh visctl1-after $S/repo/code
NO_PROXY=localhost,127.0.0.1,::1 no_proxy=localhost,127.0.0.1,::1 python3 $K/heldload-ctl.py | grep -v locust
(cd $J/visctl1-after/work && docker compose -p $P --profile store-down down -v) 2>&1 | tail -1
bash $K/judge-ctl.sh visctl1-before $S/before
(cd $J/visctl1-before/work && docker compose -p $P --profile store-down down -v) 2>&1 | tail -1
echo "$(date -u +%T) judge-ctl: done"
