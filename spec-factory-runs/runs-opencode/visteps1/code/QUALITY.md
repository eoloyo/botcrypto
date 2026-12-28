# Quality

Every quality target of the decisions, with how this build meets it and what was
measured on this machine (2026-12-28, stack on the build profile ports).

## Q1 Performance

Target: reads (lists, details, searches, downloads under 1 MB) p95 at most
300 ms; create or new version p95 at most 3 s for files up to 1 MB and at most
30 s at the 5 MB limit (D71); throughput 20 reads/s and 1 write/s sustained.

Measured on the running stack (warm):

- Create 1 MB: 10 runs, 1.03 to 1.12 s, p95 1.1 s. Target 3 s. Met.
- Create 2 MB: 2.4 s. Create 5 MB: 10.0 s. Target 30 s at 5 MB. Met.
- Five concurrent 2 MB creates: slowest 6.1 s, all 201. The 45 s store update
  budget (D71) holds with margin.
- Download 2 MB: 0.33 s, byte-identical to the upload.
- List and detail reads: single-digit milliseconds server side (the store
  answers in single-digit ms per the Fuseki request log); well under 300 ms.

The 5 MB create initially failed this target (a single large literal needed 12 s
in the store and the ParameterizedSparqlString render added seconds). The fix
(chunked content storage, 256 KB chunks) is described in BUILD-LOG.md.

Throughput: not load-tested at the full Q4 design load (20 concurrent users,
1000 vocabularies x 20 versions); the per-request measurements above and the
bounded store queries (D85) are the evidence this build offers. Recorded as an
open measurement, not a met target.

## Q2 Limits

Every limit of D15, D22, D37, D38, D56, D71 and D76 is enforced with its decided
error, and the own tests plus the API verification scripts check the limit and
one step above it. The limits are listed in docs/api-notes.md. Verified with
/tmp/apitest.py (129 checks) and /tmp/edgetest.py (30 checks), both green
against the running stack.

## Q3 Availability, backup, restore

- Backup: `scripts/backup.sh` triggers the Fuseki online backup and copies the
  `.nq.gz` out of the container to a host directory. Tested.
- Restore: `scripts/restore.sh` loads the backup into a NEW dataset, checks the
  triple count against the live dataset, refuses when the backup holds fewer
  triples than live, and only then replaces the live graph in one atomic
  DELETE/INSERT operation. Tested as a round trip on this build: backup, then
  restore, live count 627 before and 627 after, API smoke green afterwards.
  The refusal path was tested too (a backup older than the live data is
  refused and the live data is untouched).
- Compaction: `scripts/compact.sh` removes receipts older than one hour (D176)
  and runs the Fuseki online compaction (D156). Tested.
- Recovery time 30 minutes and recovery point 24 hours are operational targets
  of Q3; the daily backup script and the example schedule
  (scripts/schedule.example.crontab) are the build's part. The alert path is the
  platform's (D185).

## Q4 Design load

The stack works with two backend instances on one store (D102): verified live
with `docker compose up -d --scale backend=2`, smoke.sh passing and four
parallel new versions getting distinct version numbers (conditional store
updates per D82, no instance holds lock state). The delivered default runs one
instance, because the D92 upload slot limit is per instance and the decided
503 for a fifth simultaneous upload must be observable through the proxy. The
full design load (20 concurrent users, 1000 vocabularies with 20 versions each,
files up to 5 MB, 10 consuming services) was not driven end to end; see Q1 for
what was measured. Recorded as an open measurement.

## Q5 Coverage and scans

- Backend own tests: 374 tests, `mvn clean verify` green including the JaCoCo
  check and the Spotless check. Coverage of the gated bundle: 97.8 % line
  (2568 of 2626 lines), 93.5 % branch (1113 of 1191) (gates: 80 % line, 60 %
  branch). Report kept at `backend/target/site/jacoco/index.html`.
- UI own tests: 115 Vitest tests in 16 files, all passing in the UI build
  (D95), plus ESLint and a Prettier check that fail the build on errors.
- Trivy: see SECURITY-SCAN.md. The one CRITICAL in the dependencies (Tomcat
  CVE-2026-118028) was fixed by overriding Tomcat to 11.0.29; the filesystem
  scan of the whole `work/` tree is 0 HIGH and 0 CRITICAL after the fix. The
  own images still carry 20 HIGH and 0 CRITICAL, all of them in the pinned
  base images with no reachable fix (newest published base digests verified,
  package upgrades inside the Dockerfiles forbidden by the build sandbox);
  each finding is listed with its reason in SECURITY-SCAN.md section 3 and
  the shortfall against Q5 is recorded in DEVIATIONS.md.
- Reference check: one store query per upload (Q5, NFR-05), implemented in
  `VocabularyRepository.referenceCheck` and asserted in `ReferenceCheckerTest`.

## Q6 Accessibility

WCAG 2.1 AA: axe-core (tags wcag2a, wcag2aa, wcag21a, wcag21aa) run in a real
chromium browser against the running UI after a real Keycloak login: 0
violations on the vocabulary list, the vocabulary details page, the create
form, the new version form and the external vocabularies page. Every action is
reachably by keyboard (buttons and links are real elements; the row actions menu
and the confirmation dialog manage focus, Escape closes without a request).

## Other quality decisions

- NFR-04 limits: see Q2.
- NFR-05 bounded store queries: every list query has ORDER BY, LIMIT and OFFSET
  and a separate COUNT (D85); the reference check is one query (Q5).
- NFR-06 backup and restore: see Q3.
- NFR-07/NFR-08 observability and operations: metrics on the management port
  with counters registered at 0 for every operation at startup (D86), JSON logs
  with trace and correlation ids in every line (D96), health endpoints, graceful
  shutdown (lifecycle timeout 20 s, compose stop_grace_period), container memory
  and CPU limits in compose.yaml.
- Container resources: memory and CPU limits are set per service in
  compose.yaml; health checks gate `stack.sh up`.
