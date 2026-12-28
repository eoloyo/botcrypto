#!/bin/bash
# 1 copy of the build when the fix round starts; 2 when the run ended: the rest steps if only the load test failed; 3 judge both; 4 load
cd /root/vm; L=visteps1.log; W=/root/vm/runs/simpl-open-vocabulary-manager-visteps1/build/work; K=/root/vm/keep
export NO_PROXY=localhost,127.0.0.1,::1 no_proxy=localhost,127.0.0.1,::1
bash $K/trial-compactor.sh > $K/trial-compactor.log 2>&1 &
snap() { [ -e $K/visteps1-before ] || { mkdir $K/visteps1-before; tar cf - -C $W --exclude=node_modules --exclude=target . | tar xf - -C $K/visteps1-before; echo "$(date -u +%T) snapshot before the fix round"; }; }
until grep -q 'trial: exit' $L; do grep -q '^fix:' $L && snap; pgrep -f 'bash trial.sh' >/dev/null || { sleep 5; break; }; sleep 2; done
echo "$(date -u +%T) run ended: $(tail -1 $L)"
if grep -q 'step load failed' $L; then
  sed 's/--from ${1:-write}/--only verify,design,report,export/; s/trial: exit/trial-rest: exit/' trial.sh > $K/trial-rest.sh; bash $K/trial-rest.sh >> $L 2>&1; tail -1 $L
elif ! grep -q 'trial: exit 0' $L; then echo "trial-after: STOPPED, look at the log"; exit 1; fi
bash $K/judge-any.sh visteps1-after $W
python3 $K/trial-heldload.py
[ -e $K/visteps1-before ] && bash $K/judge-any.sh visteps1-before $K/visteps1-before
echo "$(date -u +%T) trial-after: done"
