#!/bin/bash
# Dynamic scans (Schemathesis 4.35.3, ZAP) after reinstalling the tools, 19 Dec.
S=/root/src/spec-factory-runs; L=$S/m5-security-scan.log
for r in mistral5fix1 nanoapi1 nanofix1; do
  W=$S/simpl-open-vocabulary-manager-$r/build/work
  echo "== $r $(date -u +%T)" >> $L
  (cd $W && bash stack.sh up) >> $L 2>&1
  python3 /root/bin/dyn-scan.py $r >> $L 2>&1
  (cd $W && bash stack.sh down) >> $L 2>&1
done
echo "== dyn3 done $(date -u +%T)" >> $L
