#!/usr/bin/env bash
# Every hour: copy the models' reasoning (redacted, compressed) to ~/src/spec-factory-runs/reasoning-archive. No git.
while true; do
  python3 /root/bin/save-reasoning.py --repo /root/src/spec-factory-runs/reasoning-archive-root > /dev/null 2>> /root/reasoning-saver.log
  sleep 3600
done
