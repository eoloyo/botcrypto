#!/bin/bash
# load step of the trial: the build's own compaction when the store passes 1.5 GB
W=/root/vm/runs/simpl-open-vocabulary-manager-visteps1/build/work; V=/var/lib/docker/volumes/vm-factory-run14-msds1_fuseki-data/_data
until grep -q '^load:' /root/vm/visteps1.log; do pgrep -f 'bash trial.sh' >/dev/null || exit; sleep 3; done
while [ "$(grep -cE '^[a-z_]+:$' /root/vm/visteps1.log)" = "$(grep -nE '^[a-z_]+:$' /root/vm/visteps1.log | grep -n ':load:' | tail -1 | cut -d: -f1)" ] && pgrep -f 'bash trial.sh' >/dev/null; do
  s=$(timeout 20 du -sm $V 2>/dev/null | cut -f1)
  [ "${s:-0}" -gt 1500 ] && echo "$(date -u +%T) $s MB: $(bash /root/vm/keep/compact.sh $W 2>&1 | tail -1 | cut -c1-120) -> $(du -sm $V | cut -f1) MB"
  sleep 4; done
