# Quality

This file states how the build meets the quality targets of the decisions
(Q1 to Q6, NFR-04 to NFR-08, D191 and D202) and what was measured. Numbers come
from the final runs of this build.

## Summary

| Target | Result | Evidence |
|---|---|---|
| Q1 response time and throughput | Sample met; full D99 design load not run locally | 60 s load sample, 5 MB upload e2e, see below |
| Q2 limits | All limits enforced with a defined problem response and tests at the limit and above | Tests listed below |
| Q3 availability and recovery | `Availability: not measured; needs production monitoring` (D191). RTO 30 minutes and RPO 24 hours stated. Backup and restore round trip passed in 9 s | `ops/test-backup-restore.sh` |
| Q4 design load and scaling | Two backend instances on one store supported and verified; `stack.sh up` starts the default single backend and the finish line scales to two. No lock or session state in the backend | `stack.sh`, `compose.yaml`, `smoke.sh`, `ApiIntegrationTest` |
| Q5 maintainability | Backend line 94.16 %, branch 84.47 %. UI lines 88.3 %, branches 82.63 %. `trivy fs` 0 HIGH / 0 CRITICAL. One reference query per upload | JaCoCo, Vitest coverage, Trivy, `VocabularyStore.lookupReferences` |
| Q6 accessibility | 0 axe violations on 6 pages; keyboard actions tested | Playwright `ui/e2e/ui-e2e.mjs` with axe-core 4.14.1 |

## Measured results

### Own tests and coverage

- Backend: `mvn -o verify` runs 92 tests, 0 failures, 0 errors.
  JaCoCo: line 3000 of 3186 = 94.16 %, branch 1305 of 1545 = 84.47 %.
  The `jacoco:check` gate enforces line at least 80 % and branch at least
  60 %. Spotless checks 58 Java files clean.
- User interface: `npm run test` runs 96 tests in 12 files, all pass.
  Vitest v8 coverage: statements 88 %, branches 82.63 %, functions 78.86 %,
  lines 88.3 %. Every view has its own component test file under `ui/tests`.
  ESLint has 0 errors; Prettier `format:check` passes; `npm run build` passes.
- End to end: `npm run e2e` runs 16 Playwright tests against the real stack
  and real Keycloak. All pass. It covers the main admin flow, the D209
  confirmation dialog (focus on Cancel, Escape and Cancel send no request),
  viewer restrictions, no-token redirect, every problem type UI text, store
  down 503, 409/413/400/403 form errors, a 5 MB upload, list dialog Cancel
  focus, filter-then-page race, and axe on six pages.
- RDF shapes: `ShaclValidationTest` validates all four named graphs against
  `shacl/*.ttl` with Apache Jena SHACL and checks that a missing required
  property is reported.

### Q1 response time and throughput

The 60 s load sample (`ops/load-check.mjs`) against the final running stack
produced:

- 1200 reads and 61 writes, 0 errors.
- Read rate 19.99 per second, write rate 1.02 per second.
- Read p95 17.7 ms (target at most 300 ms); write p95 53.1 ms (target at
  most 3 s).
- Per operation read p95: list 17.2 ms, details 11.0 ms, versions 20.9 ms,
  search 11.5 ms, download 15.2 ms.

The 5 MB upload test in Playwright completed in 6.5 s against the 30 s
target of D71.

The full D99 load (1000 vocabularies with 20 versions each, 20 concurrent
users, 5 minutes at 20 reads per second and 1 write per second) is not run
inside this build. Seeding 20 000 versions through the API at about one write
per second takes over five hours. D188 gives the measurement to step 70 on
the store as it is then. The sample above shows the measured p95 values, but
the full design-load target is not claimed as measured here.

### Q2 limits

| Limit | Value | Error | Tests |
|---|---|---|---|
| Vocabulary name | 3 to 64 characters, `^[A-Z][A-Za-z0-9]*$` | 400 with issue | `WebHelpersTest.pathValidation`, `ui/tests/utils.spec.ts`, `ui/e2e/ui-e2e.mjs` |
| Description and change log | 1 to 1000 characters after trimming | 400 with issue | `ApiIntegrationTest.createVocabularyFieldErrors`, `ui/tests/VocabularyCreateView.spec.ts` |
| Uploaded file | 5 MB (5 242 880 bytes) | 413 with issue `vocabularyFile` | `WebHelpersTest.multipartFormParseAndLimits`, `ApiIntegrationTest.mediaTypesSizesAndHeaders`, Playwright 5 MB test |
| Whole multipart request | 6 MB | 413 | `WebHelpersTest.apiFilterPreRoutingChecks`, `ApiIntegrationTest.mediaTypesSizesAndHeaders` |
| JSON body | 1 MB | 413 | `WebHelpersTest.jsonBodyParsingAndLimits`, `ApiIntegrationTest.mediaTypesSizesAndHeaders` |
| Multipart parts | at most 64, non-empty names, no unknown or repeated field | 400 | `WebHelpersTest.multipartFormParseAndLimits`, `ApiIntegrationTest.mediaTypesSizesAndHeaders` |
| Page size | 1 to 100, default 20 | 400 | `WebHelpersTest.pagination`, `ApiIntegrationTest.validationAndOrdering` |
| Search array | 1 to 100 items | 400 | `WebHelpersTest.queryParams`, `ApiIntegrationTest.searchValidationAndResultOrder` |
| External aliases | at most 20 and unique | 400 | `ui/tests/ExternalVocabularyCreateView.spec.ts`, `ServiceUnitTest.externalServiceCreateValidationAndRetry` |
| Validation report | at most 1000 issues, `truncated` flag | 400 | `TurtleValidatorTest.truncatesOverOneThousandErrors`, `ui/tests/components.spec.ts` |
| Concurrent uploads | 4 slots per backend instance, fifth gets 503 with `Retry-After` | 503 | `WebHelpersTest.apiFilterMultipartSlotsGive503OnFifth` |
| Integers | positive 32-bit values; no integer overflow | 400 | `WebHelpersTest.pathValidation`, `WebHelpersTest.queryParams` |
| Request URI and headers | 414 and 431 at the proxy and the backend | 414, 431 | `ApiIntegrationTest.methodsRoutingPathsAndLimits`, `ui/e2e/ui-e2e.mjs` |

Each limit has a test at the boundary and one above it.

### Q3 availability and recovery

Availability: not measured; needs production monitoring.

The target of 99.5 % in office hours is accepted as not measurable in a
factory build (D191). Recovery is measured:

- RTO target 30 minutes. Measured backup, copy, restore and compaction round
  trip on the local stack: 9 seconds.
- RPO target 24 hours. A daily backup of the whole store is scheduled in
  `ops/schedules/daily-backup.cron`; the backup archive is copied to
  `BACKUP_TARGET`, outside the host.
- `ops/backup.sh` exports all four named graphs with a manifest and SHA-256
  sums.
- `ops/restore.sh` loads the archive into a new Fuseki dataset, checks every
  graph count, and only then replaces the target dataset. A count mismatch
  aborts and leaves the old dataset untouched.
- `ops/compact.sh` runs the Fuseki online compaction with `deleteOld=true`
  and polls the task to completion. The example weekly schedule runs after
  the daily backup (`ops/schedules/weekly-compaction.cron`).
- `ops/test-backup-restore.sh` runs the complete round trip on every build and
  checks that a probe created after the backup is gone after the restore.

### Q4 design load and scaling

- The backend is stateless. No session, no in-process write lock and no
  local cache other than the realm key cache, which any instance can refill.
- `stack.sh up` starts the default single backend on one store behind the
  nginx proxy. The stack can run two or more instances on the same store with
  `docker compose -p vm-factory-run14-msds1 -f compose.yaml up -d --scale
  backend=2 --wait`. Nothing fixes a container name or a host port per
  backend. The finish line uses the two-instance form (D102).
- Every write is a conditional store update with a `vm:lastChangeId` token,
  retried up to five times inside the D71 budget, then 503 (D82, D157).
  `VocabularyStoreTest.concurrentInsertVersionOnlyOneWins` and
  `ApiIntegrationTest.versionsIdenticalSearchPagingAndConcurrency` check the
  race. `smoke.sh` passes with one backend and after scaling to two backends
  through the proxy. No sticky sessions are used.

### Q5 maintainability

- Backend coverage: line 94.16 % (target at least 80 %) and branch 84.47 %
  (target at least 60 %).
- UI coverage: lines 88.3 %, branches 82.63 %.
- `trivy fs --severity HIGH,CRITICAL` on `work/` gives 0 HIGH and
  0 CRITICAL.
- Image scans and the remaining base image findings with reasons are in
  `SECURITY-SCAN.md`.
- `VocabularyStore.lookupReferences` answers the reference check with one
  SPARQL query per upload, bounded with `LIMIT 1001`. The validator receives
  the result and does not call the store again. Tests:
  `VocabularyStoreTest.lookupReferencesAndSearchInternal`,
  `TurtleValidatorTest.extractReferences`.
- Every list query has `ORDER BY`, `LIMIT` and `OFFSET`; the total comes from
  a separate count query (D85, D188). No store query runs without a limit.

### Q6 accessibility

- WCAG 2.1 AA: Playwright with axe-core 4.14.1 reports 0 violations on the
  vocabulary list, vocabulary details, create form, new version form,
  external vocabulary list and external vocabulary form.
- The D209 confirmation dialog moves focus to Cancel, closes on Escape and
  Cancel without sending a request, and returns focus. It is tested in
  `ui/e2e/ui-e2e.mjs` and in the component tests.
- Tables have `aria-sort` on sortable headers, buttons have accessible names,
  errors use `role="alert"`, success messages and the deprecation banner use
  `role="status"`, and the validation report has the named region
  `Validation report`.
- Actions are reachable by keyboard; the list, details and form tests use
  keyboard interaction and focus checks.

## NFR-04 to NFR-08

### NFR-04 limits

Every limit in the Q2 table is enforced and returns a defined problem
response, never a crash or a timeout.

### NFR-05 bounded resources

- Container limits in `compose.yaml` (variables with the D202 defaults):
  backend 2 CPU and 1536 MB per instance, store 2 CPU and 2 GB, Keycloak
  1 CPU and 1 GB, proxy and UI 0.5 CPU and 256 MB. `docker inspect` confirms
  the limits are applied: backend Memory=1610612736 NanoCpus=2000000000,
  store 2147483648 / 2000000000, proxy 268435456 / 500000000, Keycloak
  1073741824 / 1000000000.
- The JVM uses `-XX:MaxRAMPercentage=75`.
- Upload admission: 4 slots per backend instance; the fifth concurrent upload
  gets 503 with `Retry-After`.
- Store queries are bounded; the largest limit is 100 plus one, except the
  reference lookup with `LIMIT 1001` (one query per upload, Q5).
- Realm keys are cached with one in-flight fetch and a 10 s cooldown.
- All store and key calls have connect, read and write timeouts and circuit
  breakers.

### NFR-06 availability, backup and restore

Availability is stated above. The backup procedure is `ops/backup.sh`
(export all graphs, manifest, SHA-256, copy outside the host). The restore
procedure is `ops/restore.sh` (new dataset, count check, replace only on
match). The compaction procedure is `ops/compact.sh` with the weekly schedule
after the daily backup. The restore is tested on every build by
`ops/test-backup-restore.sh`. The round trip measured 9 seconds.

### NFR-07 health and graceful shutdown

- Container health checks use the liveness probe
  `/actuator/health/liveness` on management port 8081. It does not check the
  store or Keycloak, so a backend stays healthy while the store is down
  (D152).
- `GET /v1/health` is the readiness view. It checks the store with one
  bounded call and reports the cached key state without fetching keys
  (D44, D134).
- `server.shutdown: graceful` with a 20 s phase timeout. Compose sets
  `stop_grace_period: 25s` for the backend and 30 s for the store so the
  graceful phase can finish.
- The proxy waits for the backend health check and exposes its own
  `/healthz` health check.

### NFR-08 observability

- Structured JSON logs in Logstash format. Every line carries `traceId` and
  `correlationId`; a request line carries `operationId` and `userId` (the
  token subject, never an email or token). Lines about a vocabulary carry
  `vocabularyName` and, when known, `version` (D80, D96, D173).
- The service reads `traceparent` and `X-Correlation-Id`, creates them when
  absent, returns `X-Correlation-Id`, and forwards both to the store and the
  identity provider (D86).
- Prometheus metrics on the management port at `/actuator/prometheus`:
  `vocabulary_api_requests_total`, `vocabulary_api_errors_total` by status,
  and `vocabulary_api_duration_seconds`, tagged by operation. Counters and
  timers are registered at 0 for every operation and every error status when
  the service starts. Test:
  `BasicsTest.metricsRegisteredAtStartForEveryOperation` and
  `WebHelpersTest.operationMetricsRegisteredAtZeroAndRecorded`.
- The management port 8081 is not published to the host and nginx never
  forwards `/actuator`. Through the UI proxy `/actuator/prometheus` returns
  404 problem JSON; on the API port the backend follows D67 and returns 401
  without a token and 404 with a valid token. `smoke.sh` checks the proxy
  path (D120, D190).
- No tracing backend is part of the build (D86).

## Decisions accepted as not measurable or deferred

- D191: `Availability: not measured; needs production monitoring`.
- D202: CPU and memory defaults are the values above and are variables in
  `compose.yaml`.
- D185: TLS, encryption at rest, failed-token limiting and alerting are
  platform items, recorded in `DEVIATIONS.md` and `THREATS.md`.
- Q1 full D99 load is measured by step 70 on the store as it is then (D188).
  The sample measurements and the 5 MB test are above.
