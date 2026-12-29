#!/bin/bash
# our own compaction for the load tests (the build's script leaves the old copies). $1 = folder of the build
PW=$(grep ^STORE_UPDATE_PASSWORD= $1/.env | cut -d= -f2-)
docker compose -p vm-factory-run14-visctl1 -f $1/compose.yaml exec -T -e PW="$PW" fuseki sh -c '
A="--user=updater --password=$PW"; B=http://localhost:3030
T=$(wget -q -O - $A --post-data="" "$B/\$/compact/vocabulary?deleteOld=true" | grep -oE "taskId\" : \"[0-9]+" | grep -oE "[0-9]+$"); [ -n "$T" ] || exit 1
for i in $(seq 120); do R=$(wget -q -O - $A "$B/\$/tasks/$T"); case "$R" in *finished\"*) case "$R" in *"\"success\" : true"*) echo ok; exit 0;; *) echo "$R"; exit 1;; esac;; esac; sleep 1; done; exit 1'
