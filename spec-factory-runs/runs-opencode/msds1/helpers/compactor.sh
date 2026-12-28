#!/bin/bash
# during the load step only: run the build's own ops/compact.sh when the store's volume passes 1.5 GB
W=/root/vm/runs/simpl-open-vocabulary-manager-msds1/build/work; V=/var/lib/docker/volumes/vm-factory-run14-msds1_fuseki-data/_data
PW=$(grep ^STORE_ADMIN_PASSWORD= $W/.env | cut -d= -f2-)
while pgrep -f "pipeline/run.py" >/dev/null; do
  s=$(timeout 20 du -sm $V 2>/dev/null | cut -f1)
  if [ "${s:-0}" -gt 1500 ]; then
    IP=$(docker inspect vm-factory-run14-msds1-store-1 --format '{{range .NetworkSettings.Networks}}{{.IPAddress}} {{end}}' | awk '{print $1}')
    b=$(date +%s); out=$(FUSEKI_URL=http://$IP:3030 FUSEKI_ADMIN_PASSWORD=$PW bash $W/ops/compact.sh 2>&1 | tail -1 | cut -c1-160)
    echo "$(date -u +%T) ${s} MB -> $(du -sm $V | cut -f1) MB in $(( $(date +%s)-b ))s: $out"
  fi; sleep 4; done; echo "$(date -u +%T) run over"
