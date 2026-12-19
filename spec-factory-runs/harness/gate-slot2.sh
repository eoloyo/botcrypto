#!/bin/bash
# Second gate slot (dsflash1 only: its archived copy lacked fuseki/dist, restored 19 Dec from the Apache archive, SHA-512
# checked). Freeze nano6 after nanomedfix1's agent, wait until it has no live children, run the gate, resume nano6.
L=/root/src/spec-factory-runs/gate/slot.log; log(){ echo "$(date -u '+%F %T') UTC $*" >> $L; }
N=$(pgrep -f '^bash /root/bin/nano6-mistralapi-runs.sh' | head -1); log "slot 2: nano6 pid $N, waiting for nanomedfix1's agent"
until grep -q 'nanomedfix1: agent exited' /root/src/spec-factory-runs/mistralapi-runs.log; do sleep 30; done
kill -STOP $N; log "nano6 frozen"
while ps --ppid $N -o stat= | grep -qv Z; do sleep 30; done; log "nano6 idle, gate stack (dsflash1) starts"
trap 'kill -CONT $N; log "nano6 resumed"' EXIT
python3 -u /root/bin/release-gate.py stack dsflash1 >> $L 2>&1
python3 -u /root/bin/release-gate.py diff sonnetcc1 dsflash1 nanofuzz1 >> $L 2>&1
kill -CONT $N; log "nano6 resumed (before the report)"
python3 -u /root/bin/release-gate.py report sonnetcc1 dsflash1 nanofuzz1 >> $L 2>&1
log "gate slot 2 done"
