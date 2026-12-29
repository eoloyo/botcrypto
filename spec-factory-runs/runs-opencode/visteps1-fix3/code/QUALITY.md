# Quality

Every quality target of the decisions, with how this build meets it and what was
measured on this machine (2026-12-28 and 2026-12-29, stack on the build profile
ports).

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

Throughput at the full D99 design seed (1000 vocabularies with 20 versions
each, plus 15 test vocabularies), measured on the running stack with a load mix
of 20 reads/s and 1 write/s offered for 3 minutes, everything on this machine:

| Operation | p95 before the fix | p95 after the fix | Target p95 |
|---|---|---|---|
| GET /vocabularies | 289 ms | 133 ms | 300 ms |
| POST /vocabularies/searches (100 items) | 1408 ms | 97 ms | 300 ms |
| POST /vocabularies/{name}/versions (0.2 MB) | not measured before | 452 ms | 3000 ms |
| all other reads | under 300 ms | under 300 ms (unchanged) | 300 ms |

Achieved read rate: 13.7 of the 20 offered reads/s before the fix (the slow
search blocked the reader threads), 20.0 of 20 after it (100 percent of
offered), with no errors. A second after-fix run of 2 minutes with valid 0.2 MB
writes at 1/s gave the same read p95 values (145 ms and 104 ms) and write p95
452 ms. Results are unchanged by the fix: 18 representative responses (list
pages, sorts, filters, details, versions, searches, external operations,
health) captured before and after are byte-identical. The cause and the fixes
(VALUES clauses instead of IN filters and a 100-way OR, textual LIMIT/OFFSET,
list page query without the version join, lean count query) are described in
BUILD-LOG.md.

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
  and runs the Fuseki online compaction (D156) with `deleteOld=true`, then
  removes any older dataset generations that are still there and verifies that
  exactly one generation remains and the store answers; it exits non-zero
  instead of reporting success when no space was freed. Verified live on the
  seeded store: 416080910 bytes apparent before, 340582557 bytes after, one
  `Data-NNNN` generation before and after, vocabulary count and content
  downloads unchanged. The earlier version of the script missed the
  `deleteOld` parameter (its default is false) and kept a full older copy per
  run; that leak is fixed and proven gone.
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
data side of the design load (1000 vocabularies with 20 versions each) is
loaded and measured under Q1; the 20 concurrent users and 10 consuming services
are represented by the 20 reads/s + 1 write/s mix measured there.

## Q5 Coverage and scans

- Backend own tests: 379 tests, `mvn clean verify` green including the JaCoCo
  check and the Spotless check (2026-12-29, second repair round). Coverage:
  97.69 % line (2620 of 2682 lines), 93.52 % branch (1140 of 1219) (gates:
  80 % line, 60 % branch). Report kept at `backend/target/site/jacoco/index.html`.
- UI own tests: 124 Vitest tests in 17 files, all passing in the UI build
  (D95), plus ESLint and a Prettier check that fail the build on errors.
- Trivy: see SECURITY-SCAN.md. The one CRITICAL in the dependencies (Tomcat
  CVE-2026-118028) was fixed by overriding Tomcat to 11.0.29; the filesystem
  scan of the whole `work/` tree is 0 HIGH and 0 CRITICAL after the fix
  (re-run on 2026-12-29 after the second repair round). The own images still
  carry 39 HIGH and 0 CRITICAL (2 in the backend image, 9 in the proxy image,
  9 in the ui image, 19 in the store image), all of them in the pinned
  base images with no reachable fix (newest published base digests verified,
  package upgrades inside the Dockerfiles forbidden by the build sandbox).
  The store image carried 21 CRITICAL in its bundled Silk jar until the second
  repair round removed that unused jar under the owner decision of 2026-12-29
  (SECURITY-SCAN.md section 3.4, DEVIATIONS.md); it now scans 0 CRITICAL.
  Each remaining finding is listed with its reason in SECURITY-SCAN.md
  section 3 and the shortfall against Q5 is recorded in DEVIATIONS.md.
- Reference check: one store query per upload (Q5, NFR-05), implemented in
  `VocabularyRepository.referenceCheck` and asserted in `ReferenceCheckerTest`.

## Q6 Accessibility

WCAG 2.1 AA: axe-core (tags wcag2a, wcag2aa, wcag21a, wcag21aa) run in a real
chromium browser against the running UI after a real Keycloak login: 0
violations on the vocabulary list, the vocabulary details page, the create
form, the new version form and the external vocabularies page. Every action is
reachable by keyboard (buttons and links are real elements; the row actions menu
implements the WAI-ARIA menu button keyboard model and the confirmation dialog
manages focus, Escape closes without a request). Verified in a real browser on
2026-12-29 with 21 checks: the keyboard flow (focus the actions button, Enter,
arrow keys, Enter) opens the "Update vocabulary status" dialog, the focus lands
on Cancel, and Escape, Cancel and the Close button each dismiss the dialog with
no PATCH request; the focus trap wraps and the menu arrows wrap around.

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
