#!/bin/bash
# Run the release gate's stack checks in a slot of the nano6 sequence: after nanodsfix1's agent exits, freeze the
# sequencer (its current child, the judge, finishes), wait for it to have no children, run the gate, then resume it.
L=/root/src/spec-factory-runs/gate/slot.log; log(){ echo "$(date -u '+%F %T') UTC $*" >> $L; }
N=$(pgrep -f '^bash /root/bin/nano6-mistralapi-runs.sh' | head -1); log "nano6 pid $N"
until grep -q 'nanodsfix1: agent exited' /root/src/spec-factory-runs/mistralapi-runs.log; do sleep 30; done
kill -STOP $N; log "nano6 frozen"
while ps --ppid $N -o stat= | grep -qv Z; do sleep 30; done; log "nano6 idle, gate stack starts"
trap 'kill -CONT $N; log "nano6 resumed"' EXIT
python3 /root/bin/release-gate.py stack sonnetcc1 dsflash1 nanofuzz1 >> $L 2>&1
python3 /root/bin/release-gate.py diff sonnetcc1 dsflash1 nanofuzz1 >> $L 2>&1
log "gate stack done"
