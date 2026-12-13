#!/bin/bash
# Clears Docker's build cache when free disk space drops below 3 GB.
while true; do
  a=$(df --output=avail -B1G / | tail -1 | tr -d ' ')
  if [ "$a" -lt 3 ]; then echo "$(date -u '+%F %T') avail ${a}G, pruning"; docker builder prune -af >/dev/null 2>&1; fi
  sleep 300
done
