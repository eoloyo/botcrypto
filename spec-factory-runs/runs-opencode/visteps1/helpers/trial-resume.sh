#!/bin/bash
# after the full disk: own load test again (empty store, working clean-up), then the chain
cd /root/vm; echo "$(date -u +%T) resume from load after the full disk" >> visteps1.log
bash trial.sh load >> visteps1.log 2>&1
