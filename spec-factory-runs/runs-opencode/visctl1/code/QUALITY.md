# Quality targets

Every Q decision with how this build meets it and what was measured on this machine.

## Q1 Response time and throughput

Measured on the running stack (compose project vm-factory-run14-visctl1, default
container limits of D202), after warm-up, through the proxy on port 8196:

| Measurement | Result | Target |
| --- | --- | --- |
| List reads, n=60 | p50 24.0 ms, p95 67.2 ms, max 78.3 ms | p95 at most 300 ms |
| Creates with a 897 byte file, n=10 | p50 48.6 ms, p95 115.8 ms | p95 at most 3 s for files up to 1 MB |
| Sustained reads, 4 clients, 5 s | 269 requests, 53.8 rps, 0 errors | 20 reads per second with no errors |

Honest limits of the measurement: the store holds the test data of this build (tens of
vocabularies), not the full Q4 design load of 1000 vocabularies with 20 versions each,
and the 5 MB create case was not timed here. The 5 MB write path was exercised
functionally (limit tests at and above the limit), not for latency.

## Q2 Limits

The limits of D15, D22, D37, D38, D56, D71 and D76 are enforced with a defined error and
have a test at the limit and one above it:

- 5 MB file and 6 MB request: `RequestSupportTest` (5 MB and 6 MB boundaries), live
  checked with curl.
- page and pageSize bounds: `RequestSupportTest`, `PagingTest`.
- name, description, change log lengths and pattern: `RequestSupportTest`,
  `VocabularyControllerTest`, UI `turtle.test.ts`.
- search array sizes: `ExternalVocabularyControllerTest`, `VocabularyControllerTest`.
- aliasUris at most 20, no duplicates: `ExternalVocabularyControllerTest`.
- write time budget (D71): the update timeout of 45 s in `FusekiStoreGateway`, tested in
  `FusekiStoreGatewayTest`.

## Q3 Availability and recovery

- Backup: `scripts/backup.sh` (daily, whole store, writes frozen briefly). Restore:
  `scripts/restore.sh` loads the backup into a staging copy, counts the triples and
  refuses to replace the live store when the backup is emptier (D89).
- Round trip tested on this build: backup took 523 triples; after one more create the
  live store held 546 triples and the restore was refused ("the backup is emptier than
  the live store"); with `--force` the restore completed and the restored count matched
  the backup count exactly (523), and the API served the restored data.
- Recovery time objective 30 minutes and recovery point 24 hours are operational targets
  for the platform; the daily backup script and the tested round trip are the component's
  part. Availability 99.5 % in office hours is a platform target (D191); the component
  stays up while the store is down (liveness on the management port, D152) and answers
  503 with Retry-After (D44).

## Q4 Design load and scaling

One backend instance (D81, D189); scale up, not out. Container limits per D202 are set in
`compose.yaml` (backend 2 CPU / 1.5 GB, store 2 CPU / 2 GB, Keycloak 1 CPU / 1 GB, proxy
0.5 CPU / 256 MB) and can be overridden through `.env`. The upload slots (4 concurrent
creates per instance, D92) and the store query bounds (D85) protect the design load.

## Q5 Maintainability

- Own tests: 619 backend tests (`mvn verify`, all green) plus 27 UI unit tests
  (`npm run test`) plus two Playwright end-to-end scripts and an axe script in
  `scripts/`.
- Coverage: JaCoCo reports 99.1 % line and 97.5 % branch coverage for the backend
  (report kept in `coverage/jacoco` and `backend/target/site/jacoco`). `mvn verify`
  enforces the Q5 minimums (line 0.80, branch 0.60) with the JaCoCo `check` goal, so the
  build fails when coverage drops below the target.
- Every layer has tests: domain (`VocabularyServiceTest`, `ExternalVocabularyServiceTest`),
  store (`StoreClientTest`, `FusekiStoreGatewayTest` against a real local HTTP server,
  `CircuitBreakerTest`), web (`RequestSupportTest`, controller tests), security
  (`TokenServiceTest` with real signed JWTs, `AuthFilterTest` for the check order),
  validation, problem mapping, metrics and configuration.
- Trivy: the dependency scan is clean (0 HIGH, 0 CRITICAL after the Vue upgrade). The
  own backend image went from 19 HIGH to 2 HIGH by switching the base image; 2 HIGH
  remain (CVE-2026-150246 in the Ubuntu login/passwd packages) because the fixed version
  is not inside the newest base image tag and no package installs are allowed in the
  Dockerfile. Q5's "no HIGH or CRITICAL in own images" is therefore missed by 2 HIGH in
  the backend image; the proxy image keeps 9 HIGH and the store image 19 HIGH (base image
  packages, reasons in SECURITY-SCAN.md). See `SECURITY-SCAN.md` for all counts and
  reasons. This miss is also recorded in DEVIATIONS.md.
- The reference check needs one store query per upload (NFR-05): `ValidationServiceTest`
  asserts the single `referenceData` call.

## Q6 Accessibility

- axe-core 4.10.2 (WCAG 2.0 and 2.1 A and AA rules) run with Playwright on the list,
  the details page, the create form, the external list and the external form:
  0 violations on every page (`scripts/ui-e2e-axe.mjs`).
- Every action is reachable by keyboard: the confirmation dialog is a modal with focus
  on Cancel, keeps the focus inside and closes on Escape (tested in
  `scripts/ui-e2e-main.mjs`); menus open with Enter and close on Escape; sort headers
  are buttons.
- The decided semantics are in place: tables with column headers, actions menus named
  `Actions for <Name>`, regions `Validation report` and `Validation warnings` with their
  alert and status lines (D75, D90, D109), `aria-required` and `*` on required fields
  (D141), `aria-current` on the selected version and `aria-sort` on sortable columns
  (D163).

## Other operational qualities

- Health: liveness and readiness on the management port (D152); the health answer is
  UP, DEGRADED (store or key fetch degraded, D134) or DOWN.
- Graceful shutdown: Spring Boot stops accepting requests and closes the store pool;
  compose stops services with the default timeout.
- Observability: structured JSON logs (logstash format) with the decided fields
  (D96, D105), correlation id and traceparent on every request and answer (D86),
  Micrometer counters registered at 0 at startup for every operation and status (D86),
  Prometheus on the management port.
- Backup and restore: see Q3.
