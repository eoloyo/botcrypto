# Operations

## Start and stop

Run `bash stack.sh up` from `work/`. The command creates local secrets, builds on the host, starts two backends, and waits for API and UI readiness. Host ports are limited to API 8196, UI 4433, Keycloak 8193, and the optional store-down API 8199. Fuseki and backend management ports have no host publication.

Run `bash stack.sh down` to stop the stack. Run `bash stack.sh store-down-up` for the failure-injection backend and `bash stack.sh store-down-down` to remove it. Run `./smoke.sh` against the healthy two-replica stack.

## Backup

Set `BACKUP_TARGET` to a directory on storage outside the application host, then run:

```sh
python3 scripts/store-backup.py --target /secure-backup-location
```

The script uses Fuseki's online backup endpoint, waits for completion, copies the compressed N-Quads file, and writes a JSON manifest with SHA-256 and exact quad count. The target can be an external mounted volume or another operations-controlled copy destination. Local evidence uses a temporary target only for the round-trip test.

Example daily schedule at 02:00:

```cron
0 2 * * * cd /opt/vocabulary-manager/work && BACKUP_TARGET=/secure-backup-location /usr/bin/python3 scripts/store-backup.py >> /var/log/vocabulary-backup.log 2>&1
```

## Restore

Stop writes by stopping the backends. The restore script does this itself. Run:

```sh
python3 scripts/store-restore.py /secure-backup-location/vocabulary_TIMESTAMP.nq.gz
```

The script verifies SHA-256, loads the backup with a separate temporary JVM, and compares its quad count with the manifest. The live store stays online during this check and does not share heap with the candidate. The script replaces the live dataset only after that check. It then checks the live count and restarts both backends. A failed candidate leaves the old dataset in place. Writes made after the backup are lost, within the 24-hour RPO under D89.

## Compaction and receipt cleanup

Run compaction after backup:

```sh
BACKUP_TARGET=/secure-backup-location python3 scripts/store-compact.py
```

The command creates another backup, deletes write receipts older than one hour, and calls Fuseki online compaction with `deleteOld=true`. It needs no planned downtime.

Example weekly schedule on Sunday at 03:00, after the daily backup:

```cron
0 3 * * 0 cd /opt/vocabulary-manager/work && BACKUP_TARGET=/secure-backup-location /usr/bin/python3 scripts/store-compact.py >> /var/log/vocabulary-compact.log 2>&1
```

Operations owns installation of these schedules in production. On Fuseki 6.4.0, read and update users receive 403 from the compaction endpoint. Only admin can invoke it. The nonroot restore and compaction evidence is in `operations-evidence.json`.

## Metrics and logs

Prometheus is available only inside the stack at backend port 8081, path `/actuator/prometheus`. `smoke.sh` reads it with `docker exec`. Nginx never forwards `/actuator`. Logs are JSON for the backend and exclude email, tokens, form content, and store query text. Fuseki runs as UID 9008 with a 1536 MiB maximum heap. Its request log records the method, request URI, and status without the query string or update body.
