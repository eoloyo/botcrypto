# Build report: Simpl-Open vocabulary-manager, run vischg2

## 1. In short

The run built the Simpl-Open vocabulary-manager component (story set BP02B): a Spring Boot 4.1.2 backend on Java 21 with an Apache Jena Fuseki store (dataset `vocabulary`, E3), Keycloak 26.8.4 for identity (E1), a Vue 3 + Vite + TypeScript UI with PrimeVue unstyled and TailwindCSS (E6, D167), and an nginx proxy. It implements the SIMPL-181xx stories plus SIMPL-18452 and SIMPL-18559, and the decisions D1 to D216, E1 to E8 and Q1 to Q6, including the owner's change 1 (D211 to D214) and change 2 (D215, D216), both approved on 30 December 2026.

The score: 344 passed, 1 failed, 7 not run, of 352 scenarios (verification of step 70a). 83 of 85 live criteria pass all their scenarios. The acceptance verdict is GOOD ENOUGH. Fuzzing caused 0 server errors. Trivy finds 0 CRITICAL in the dependencies and in every image.

What it means: the build meets the good-enough bar. The single failed scenario is a test bug: the suite was not updated for decision D216, and the fix round that implemented D216 broke that scenario, which had passed before. Six of the seven "not run" scenarios actually passed in the dedicated store-down pass, but the verification did not read that report. The load step crashed on a bug in the test harness (locustfile), so the 5 MB leg of Q1 is unmeasured in this run. The design review (70c) found candidate build issues that no scenario catches: default store passwords in `application.yaml`, store least privilege that leaks through the Fuseki `/data` endpoint, no log records for denied calls and admin writes, and a missing physical data model (D87).

Assumptions I made, since nobody could answer questions: the failed scenario is classified as a test bug because D216 is the newest owner-approved decision and the suite itself asserts the opposite behaviour in `change2.feature`; the single proxy 5xx log line is identified as the deliberate 503 of the upload-slot scenario by inference, because the log values are normalized out; `tests/review/SUITE-REVIEW.md` does not exist in this run because the suite was inherited locked from run msds1 and resealed by a person for change 1 and change 2, so no step 45 review or test writer answers are available to cite.

## 2. Results

Official numbers from `report/verification.md` (step 70a, result files `api.json` and `ui.json`): **344 passed, 1 failed, 7 not run, of 352 scenarios.**

Per feature file (each scenario counted once):

| Feature | Passed | Failed | Not run | Total |
|---|---|---|---|---|
| bp02b_extra.feature | 3 | 0 | 0 | 3 |
| change1.feature | 12 | 0 | 0 | 12 |
| change1_ui.feature | 4 | 0 | 0 | 4 |
| change2.feature | 7 | 0 | 0 | 7 |
| external_vocabularies.feature | 33 | 0 | 0 | 33 |
| limits.feature | 24 | 0 | 0 | 24 |
| security_health_routing.feature | 90 | 1 | 0 | 91 |
| status_access_external_ui.feature | 16 | 0 | 0 | 16 |
| store_down.feature | 0 | 0 | 6 | 6 |
| validation.feature | 33 | 0 | 0 | 33 |
| vocabulary_creation.feature | 13 | 0 | 0 | 13 |
| vocabulary_forms_ui.feature | 21 | 0 | 0 | 21 |
| vocabulary_list_ui.feature | 14 | 0 | 0 | 14 |
| vocabulary_queries.feature | 52 | 0 | 1 | 53 |
| vocabulary_versions.feature | 22 | 0 | 0 | 22 |

Per tag kind (a scenario with several tags of one kind is counted once in that kind):

| Tag kind | Passed | Failed | Not run | Total |
|---|---|---|---|---|
| criterion (AC_) | 130 | 1 | 1 | 132 |
| decision (D, E) | 344 | 1 | 7 | 352 |
| quality (Q) | 54 | 0 | 0 | 54 |
| rule (API, BLG, DDD, MACH, NFR, OWA, SEC) | 263 | 0 | 6 | 269 |
| negative | 227 | 0 | 7 | 234 |
| ui | 55 | 0 | 0 | 55 |
| a11y | 6 | 0 | 0 | 6 |
| store-down | 0 | 0 | 6 | 6 |
| wip | 0 | 0 | 1 | 1 |
| story (SIMPL-) | 2 | 0 | 0 | 2 |
| regression | 0 | 0 | 0 | 0 |

Important nuance on the 7 not run: 6 of them (all of `store_down.feature`) **passed** in the dedicated store-down pass at 22:05:41 (`tests/work/reports/store-down.json`: "Health reports DOWN when the store does not answer", "A list read returns the decided store unavailable problem", "A create returns the decided store unavailable problem", "An open store circuit breaker answers at once", "A query error is returned without touching the unavailable store", "Authentication still precedes the store call"). The verification counted them not run because its result files list only `api.json` and `ui.json`. Counting that pass, the run is 350 passed, 1 failed, 1 not run, of 352. The 7th not run is "An internal list error returns 500 with problem details" (`vocabulary_queries.feature:82`, SIMPL-18162/AC4, D179), kept `@wip` by decision D179 because no 500 fault injection is provided.

Criteria: 85 live criteria. 85 have a scenario (100%). 83 pass all their scenarios (97.6%). The two exceptions: SIMPL-18196/AC1 (2 scenarios, 1 passed, 1 failed) and SIMPL-18162/AC4 (1 scenario, not run, `@wip` per D179). 84 of 85 have at least one passing scenario; only SIMPL-18162/AC4 has none.

Decisions: 224 decisions. 166 have a scenario (74%). 157 pass all their scenarios (70%). 9 have a scenario but not all passing: D16 (50 scenarios, 49 passed, 1 failed), D40 (2 scenarios, 1 passed, 1 failed), D17 (51 scenarios, 50 passed, 1 not run), D44 (8 scenarios, 2 passed, 6 not run), D48 (9 scenarios, 7 passed, 2 not run), D103 (1 scenario, not run), D134 (2 scenarios, 1 passed, 1 not run), D162 (37 scenarios, 36 passed, 1 not run), D179 (1 scenario, not run). 58 decisions have no scenario; most of those are scope, platform or document decisions (for example D2, D45, D61, E3, E6, Q3, Q4, Q5, D83, D85, D87 to D89, D93 to D99, D117, D120, D124, D129, D131, D135 to D137, D152, D156, D157, D167, D170, D173 to D176, D183, D185 to D191, D193, D194, D201, D202, D206, D207).

Rules tested: 20 rules. All passing except four with not-run scenarios, all caused by the store-down and wip gap above: BLG-err-problem (194 scenarios, 189 passed, 5 not run), BLG-err-sanit (2 scenarios, 2 not run), MACH-08 (2 scenarios, 1 passed, 1 not run), NFR-07 (3 scenarios, 1 passed, 2 not run).

The fix round (step 55) ran on 5 failed scenarios (`RUN.json`: `failed_before: 5`; `before-fix/api.json`: 285 passed, 5 failed, 62 not run). It fixed all 5 it was given: "65 parts are refused also when only parts with an empty name pass the limit" and "The part limit holds for a new version" (D215 raw part counting via `PartCountingValve`/`PartCounter`), "No version of a deprecated vocabulary can be made ACTIVE" and "Deprecating a vocabulary and activating a version at the same time never leaves an ACTIVE version" (D216), and "More than 64 parts returns one body issue before unknown-field checks" (D215, the scenario earlier rounds had left as "not a build bug" citing D121). It left none. It did break one scenario that passed before: "An administrator can use every write operation" passed in `before-fix/api.json` and fails after the D216 fix (detail in section 3). `RUN.json` records `replaced_cited_after: 0` and `security_new_findings: 0`.

## 3. Failures

### 3.1 Failing scenario

**"An administrator can use every write operation"** (`security_health_routing.feature:118`, tags AC_SIMPL-18196_AC1, D16, D40). The scenario creates a vocabulary, creates version 2, PATCHes the vocabulary to DEPRECATED (200), then PATCHes version 1 to ACTIVE and expects 200. The build answers 409 with detail "Vocabulary 'Vocabed16d46acc49' is deprecated. Set the vocabulary to ACTIVE first."

Cause: **test bug**. Decision D216 (change 2, approved by the owner on 30 December 2026, newest and winning over every other text) decides that no version of a deprecated vocabulary can be made ACTIVE, with exactly this 409. The build implements D216 (`VocabularyService.patchVersionStatus` plus a guarded store update in `VocabularyRepository.patchVersionStatus`), and the suite's own `change2.feature` scenario "No version of a deprecated vocabulary can be made ACTIVE" (tags D216, D4) passes against the same build. The old scenario was not updated when the suite was resealed for change 2, so the suite contradicts itself. This is not a build bug (the build follows the newest decision), not a spec gap (D216 is unambiguous), and not a reading gap of the build (the build read D216; the suite did not apply it to this scenario). The right behaviour per D216 is the 409 the build gives, or the scenario should set the vocabulary to ACTIVE first. Severity: not applicable (test bug; fix the scenario, not the build).

### 3.2 Fuzz findings (`report/fuzz-summary.md`, `report/fuzz.json`)

Schemathesis against `specs/api/vocabulary_openapi-tier1.yaml`, 20 operations, 30 examples each, seed 1: 24 failed checks, 4 explained by a decision, 20 findings, **0 server errors**. None of the 20 findings is a build bug. No step 45 flag exists to cite (no SUITE-REVIEW.md in this run, see section 1). Grouped by cause:

- **Decision the fuzz list misses (13 findings, all ST202 "schema-valid request rejected" with 400).** The published OpenAPI schema accepts inputs that the decisions reject, and the build follows the decisions:
  - Unknown or extra fields rejected: `POST /external-vocabularies/content` ("Unknown field 'ÅÜ...'") and `PATCH /vocabularies/{vocabularyName}` ("Unknown field ''."). Decided by D21/D52/D79; recorded in the build's `fuzz-known.yaml`. Root contract problem: the OpenAPI does not set `additionalProperties: false`.
  - Integer range rejections: `POST /vocabularies/searches` ("The version must be ..."), `GET /content/{vocabularyName}/versions/{version}`, `GET /vocabularies/{vocabularyName}/versions/{version}` and `PATCH /vocabularies/{vocabularyName}/versions/{version}` ("The path value '9223...'"), `GET /external-vocabularies` and `GET /vocabularies/{vocabularyName}/versions` ("The value '922337203...'"), `GET /vocabularies` ("The value '262425974...'"). Decided by D91 (integers are 1 to 2147483647), D49 (invalid path values give 400) and D22/D59 (paging ranges). D91 is not named in `fuzz-known.yaml`. Root contract problem: the OpenAPI types these as plain integers with no minimum or maximum.
  - Field length: `POST /vocabularies/{vocabularyName}/versions` ("The field 'descripti...'"). Decided by D37 (1000 characters after trimming); the contract states no `maxLength`.
  - Search array shape: stateful tests ("The array 'namespace...'"). Decided by D38/D68/D182 (precise issue names for bad search arrays).
- **Decision the fuzz list misses (3 findings, ST201 "schema-violating request accepted" with 413):** `POST /vocabularies`, `POST /vocabularies/{vocabularyName}/versions` and the stateful twin. An oversized multipart body that also breaks the schema gets 413, because size is checked before shape (D51) and above 6 MB gives 413 (D15/D76). The fuzz step explained the stateful 431 twin under D51 but left these three as findings.
- **Contract problem in the OpenAPI (6 findings, ST103 undocumented status code):** 401 "The request requires a valid bearer token" (5 times) and 431 "The request headers are too large" (1 time) in stateful tests. The published contract documents neither response; the build answers them per D16/D17 (authentication before other checks) and D158/D178 (431). `fuzz-known.yaml` records the 401/403 deviation under D17. The contract should document these responses.

The 4 checks explained by a decision in the fuzz step itself: `POST /external-vocabularies` and `POST /vocabularies` ST202 (D9: the OpenAPI types the file as binary, the decisions require valid Turtle), `GET /vocabularies` ST201 (D19: relaxed name filter pattern), stateful ST201 431 (D51). No finding is a spec gap requiring a new owner question beyond the known fact that the published contract lags the decisions (D79, D110 already record this; see R-6 in section 7). No finding is a reading gap of the build: the build read the decisions; the published contract under `specs/api/` is the lagging input.

### 3.3 Runtime errors (`report/runtime-errors.md`, `report/runtime-errors.json`)

The step read 108837 log lines across the api, ui and fuzz windows; `partly_read` and `not_read` are empty, so the logs were read in full. The messages are normalized (values removed), so the mapping of individual lines to scenarios below is inferred from the scenario set, not proven line by line. 350 distinct error messages on 2664 lines, plus 2 repeated warnings:

- 347 distinct backend error messages, 2660 lines, fuzz window only: Jena RIOT Turtle parse errors ("Out of place", "Failed to find a prefix name or keyword", "Broken token", "Undefined prefix", "Unterminated list", and similar). Caused by the fuzz test on purpose: Schemathesis sends malformed Turtle to `POST /vocabularies`, `POST /vocabularies/{name}/versions` and `POST /external-vocabularies`, and the build rejects each with the decided 400 (D9, D70). Not a build bug; no scenario fails because of them. Observation: the parser library logs these rejections at error level, which is noise but not a decided behaviour.
- 2 distinct backend error messages, 3 lines, api window: `riot: ... Undefined prefix:` (2 times) and `riot: ... Out of place: [KEYWORD:this]` (1 time). Caused by tests on purpose: negative validation scenarios that upload invalid Turtle, most plausibly `validation.feature` "Invalid Turtle returns one located syntax error and stores nothing" and "Syntax failure stops validation and leaves previous versions unchanged", `external_vocabularies.feature` "External registration checks Turtle syntax and stores nothing on failure" and "Empty external content is rejected with S6", and `vocabulary_creation.feature` "Incomplete vocabulary data is rejected and nothing is stored" (the fixture `fixtures/invalid.ttl` is a broken Turtle document). The build answers the decided 400; the RIOT logger writes the error line. Not a build bug.
- 1 proxy 5xx line, api window. Caused by a test on purpose, by inference: the only 5xx a passing api scenario deliberately produces is the 503 of `limits.feature` "A fifth simultaneous large upload gets the decided 503" (D92, D119), which passed. The `@wip` 500 scenario did not run, and no other api scenario expects a 5xx. Because the log values are normalized out, this identification is inferred; if it is not that scenario, the cause is unknown and it would be a candidate regression.
- Repeated warning 1: backend warning, 1018 lines, fuzz window: `riot: ... Unicode replacement character U+FFFD in prefixed name`. Caused by the fuzz test on purpose (malformed unicode in fuzzed Turtle, rejected with the decided 400).
- Repeated warning 2: keycloak warning, 422 lines (api 284, ui 138): `Client <value> in the realm <value> has <value> switch enabled. This client switch is deprecated` (full-scope-allowed). Caused by the test setup on purpose: the E1 realm import defines the test clients (`vocabulary-tests`, `vocabulary-tests-noaud`, `vocabulary-tests-short`) with that switch, and Keycloak 26.8.4 deprecates it. Environment/configuration, not a build bug; no scenario fails because of it.

The acceptance check `runtime_errors` is observed and NOT MET (350 errors, 2 repeated warnings). It never decides the verdict.

## 4. Traceability

Live criteria: 85.

- With a scenario at all: 85 of 85 (100%).
- With all scenarios passing: 83 of 85 (97.6%). The exceptions are SIMPL-18196/AC1 (1 of its 2 scenarios failed, section 3.1) and SIMPL-18162/AC4 (its only scenario is `@wip` not run, D179).
- With at least one passing scenario: 84 of 85 (98.8%). Only SIMPL-18162/AC4 has none.
- With code, according to the build's `TRACEABILITY.md`: 85 of 85 (100%). Section 2 of that file maps every criterion of every in-scope story to backend code, UI code and tests; SIMPL-18162/AC4 is mapped to `error/GlobalExceptionHandler.java` per D179. The 70c design review did not dispute the criterion-level code mapping.

Criteria with nothing (no scenario, no code): none. Out-of-scope stories SIMPL-28680, SIMPL-393 and SIMPL-395 are excluded per D1 and D61 and listed in `TRACEABILITY.md` section 1.

## 5. Quality of the build

### 5.1 Quality targets (Q decisions)

| Target | Target value | Measured value | Verdict |
|---|---|---|---|
| Q1 performance | reads p95 at most 300 ms; create or new version p95 at most 3 s, at most 30 s at 5 MB (D71); 20 reads/s and 1 write/s sustained | This run, `reports/load-throughput.json` (300 s, 20 users): all 14 operations under target (GET /vocabularies p95 140 ms, POST /vocabularies/searches p95 51 ms, POST /vocabularies p95 57 ms, POST .../versions p95 57 ms), 19.93 of 20 offered reads/s and 0.999 of 1 offered write/s achieved, 0 errors, `targets_met: true`. The large profile crashed after 1 request (harness bug, section 6): one 5 MB version POST p95 5756 ms against the 30 s target (met); the 5 MB create leg got 0 requests, so it is not measured in this run. `QUALITY.md` records earlier measurements on this build (28 and 29 Dec): create 1 MB p95 1.1 s, create 5 MB 10.0 s, list p95 133 ms at the D99 seed | Met where measured. The 5 MB create leg is unmeasured in this run because the load step failed |
| Q2 limits | every limit of D15, D22, D37, D38, D56, D71, D76, D169, D215 with its decided error | 54 scenarios tagged Q2 (quality kind): 54 passed, 0 failed, 0 not run; verification counts Q2 with 44 scenarios, 44 passed | Met |
| Q3 availability, backup, restore | RTO 30 minutes, RPO 24 hours | Not measured in the factory, by decision D191. The build reports manual evidence only (`QUALITY.md` Q3): backup, restore round trip with 627 triples before and after, refusal path tested, compaction verified | Not measured (by design, D191); build evidence only |
| Q4 design load | 1000 vocabularies with 20 versions each, 20 concurrent users (D99) | `load-throughput.json` ran 20 users for 300 s at the offered mix with all targets met; the report file does not state whether the store held the full D99 seed in this run. `QUALITY.md` records the D99-seed measurement of 29 Dec (list p95 133 ms, searches p95 97 ms, 20.0 reads/s sustained) | Met as measured; the seed state of this run's load is not proven in the report |
| Q5 coverage and scans | own line coverage target; no HIGH or CRITICAL in own images and dependencies (D175 scopes this) | Backend: 408 tests, `mvn clean verify` green, JaCoCo 97.29% line and 92.77% branch against the 80% and 60% gates. UI: 127 Vitest tests, ESLint and Prettier green. The engine coverage check is not configured (no `quality.line_coverage_min`), so acceptance reports "not measured". Trivy: 0 CRITICAL in deps and all images; 40 HIGH open with reasons (section 5.5). Semgrep 4 (ERROR 1, WARNING 3), 0 new | Coverage met per the build's own measurement (engine check not configured). Scans: 0 CRITICAL met; the HIGH shortfall is recorded in `DEVIATIONS.md` per D175 |
| Q6 accessibility | WCAG 2.1 AA, keyboard operable | 6 axe scenarios passed with 0 violations (`reports/axe.json`: list, details, create form, update form, external list, external registration form); the keyboard scenarios passed ("The status dialog is operable by keyboard", 3 "Cancelling a status dialog sends no request" variants) | Met. Caveat: `COVERAGE.md` records a D209 finding (focus stays on the Close button, contrary to the decided focus on Cancel) that `BUILD-LOG.md` and `QUALITY.md` contradict (focus lands on Cancel); the passing scenarios support the build claim, and the suite document was not updated |
| NFR-13 | quality targets measured and reported | 70c verdict: met. `QUALITY.md` gives Q1 to Q6 with measured values and states availability as not measured (D191) | Met per 70c; Q3 availability is the part not measured, with the reason D191 |

Mutation score: not measured. No mutation tool is in the finish line or in any report.

### 5.2 Reuse (`REUSE.md` and the 70c verdicts on REUSE-)

`REUSE.md` lists one row per capability: Keycloak 26.8.4 (E1), Nimbus JOSE + JWT 10.9.1 for token validation, Fuseki 6.4.0 as an own image on the pinned E3 base with the unused Silk jar removed, Jena 6.3.0 (ParameterizedSparqlString, RIOT), Spring Boot 4.1.2, resilience4j 2.4.0, Micrometer/Prometheus, logstash-logback-encoder 8.1, Vue 3.5.48 + Vite 6.4.6 + PrimeVue 4.5.5 + TailwindCSS 3.4.19 (E6, D167), keycloak-js 26.2.5 with PKCE, Vitest 3.2.7, n3 1.26.0 for the browser Turtle check, plus 9 named patterns (REUSE-06).

70c verdicts: REUSE-01 met, REUSE-02 met (caveat: two small regex scans, for prefix directives D171 and part counting D215, recorded in `BUILD-LOG.md` but not in `REUSE.md`), REUSE-03 met, REUSE-04 met, REUSE-05 partly (rows for http-client and participant-shared-code are missing), REUSE-06 met, REUSE-07 partly (no row for the request validation code D93, none for `PartCountingValve`/`PartCounter` or the prefix scanner), REUSE-09 met (the Silk jar removal is recorded as a deviation with proof).

### 5.3 Main 70c findings and disagreements

Five most important findings of `report/design-review.md`: (1) the physical data model is missing: D87 asks for SHACL shapes per named graph run by the build's tests and an LDM diagram; only a table exists, and no deviation note (DATA-03, DATA-22 to DATA-25 not met, D87 silently skipped); (2) no build test ties the hand written `OperationTable`, the constant limits and the nginx `trace_allow` map to `openapi-decided.yaml` (D93, D206), so drift is only caught by live fuzzing; (3) `application.yaml:52-54` falls back to baked-in store passwords, against D83, E6 and SEC-X01 (MACH-07 and SEC-X01 partly); (4) security relevant events are not logged: 403 denials, 401s and admin writes produce no log record (OWT-A09 partly, wider than the D185 deviation records); (5) store least privilege leaks: `fuseki/shiro.ini.template` gives the read user the `data` graph store endpoint, where POST or PUT writes triples, so the D83 claim is not fully true (ARCH-30 partly), plus document drift (`docs/README.md` says 370 tests and 98.1% coverage against `QUALITY.md` 408 and 97.29%; `BUILD-LOG.md` says two replicas by default while `compose.yaml` runs one).

Disagreements with the build's own documents: REUSE.md presents itself as complete but misses rows (REUSE-07); the QUALITY.md Q5 claim "one store query per upload" is not met as written (the reference check sends up to two HTTP store calls, `VocabularyRepository.java:478-513`); the OWT-A09 deviation is wider than recorded; the DEVIATIONS "not implemented as written" table is incomplete (D87 SHACL and diagram, CODE-33 and CODE-44, the D83 `/data` gap are not recorded); the REUSE.md secrets row overclaims (working default store passwords exist in `application.yaml`); the BUILD-LOG two-replica assumption contradicts `compose.yaml`. 70c judged REUSE-07, the Q5 one-query claim and the D83 least-privilege claim as reported met but not met; all recorded deviations matched the code.

### 5.4 Own test coverage and deviations from the rules

Own coverage: backend JaCoCo 97.29% line, 92.77% branch, 408 tests, gates 80/60 met (`mvn clean verify` green, Spotless clean); UI 127 Vitest tests in 17 files plus ESLint and Prettier. The engine check is not configured (no `quality.line_coverage_min` in build.yaml or project.yaml), so `report/coverage.md` and acceptance say "not checked". Mutation score: not measured.

Deviations from the rules, with rule ids, from `DEVIATIONS.md`: API-46 (problem type URNs split belgif/simpl, decided by D48); CODE-21, CODE-52 and SEC-11 (JSON lines instead of the Simpl log format and no ELK shipping, decided by D105); CODE-11 (no interfaces for single-implementation classes, D135); OWT-A07 part (no limiting of repeated token failures, D164); the D185 platform MUST rules (plain HTTP, no encryption at rest, no alerting, deferred to the platform); D83 part (store users can start a compaction, D193); Q5 (39 HIGH remain in own images, D175 with reasons); REUSE-09 and D175 (own store image with the unused Silk jar deleted, owner decision of 29 December 2026); D94 trace context part (own `TraceContextFilter` instead of Micrometer Tracing); D166 (`allowTrace=true` so the service answers TRACE itself); D158/D178 residual (a single header over 2 MB at a proxy or a request head over 8 MB at the backend still gets the server's default HTML answer). 70c additionally found unrecorded deviations: D87 (no SHACL shapes, no LDM diagram, no note), CODE-33 and CODE-44, the D83 `/data` write access, and the OWT-A09 logging gap being wider than its record.

### 5.5 Scan results (`report/scan-summary.md` against `SECURITY-SCAN.md`)

Independent Trivy scan, HIGH and CRITICAL only, 2026-12-30T22:05:58:

| Target | CRITICAL | HIGH |
|---|---|---|
| deps | 0 | 0 |
| quay.io/keycloak/keycloak-26.8.4 | 0 | 1 |
| vm-factory-run14-msds1-backend-1.0.0 | 0 | 2 |
| vm-factory-run14-msds1-fuseki-1.0.0 | 0 | 19 |
| vm-factory-run14-msds1-proxy-1.0.0 | 0 | 9 |
| vm-factory-run14-msds1-ui-1.0.0 | 0 | 9 |

Against what the build's `SECURITY-SCAN.md` says: the build fixed the one CRITICAL in the dependencies (Tomcat CVE-2026-118028, overridden to 11.0.29 in `backend/pom.xml`) and removed the unused Silk jar from the store image, which carried all 21 CRITICAL and 32 Java HIGH of the pinned base (owner decision of 29 December 2026, recorded in `DEVIATIONS.md`, proof in `SECURITY-SCAN.md` section 3.4). It accepts the remaining 40 HIGH (2 backend, 9 proxy, 9 ui, 19 fuseki, 1 keycloak) with reasons: the fixes exist in the upstream archives but no published base image carries them and the build sandbox forbids `apt-get`/`apk add` inside Dockerfiles; each finding is listed with its reason. The independent scan confirms 0 CRITICAL everywhere and the same HIGH counts. Semgrep: 4 findings (ERROR 1, WARNING 3), 0 new since the start of the cycle and 0 new against the baseline vischg1. gitleaks not run, Opengrep not run. Sonar not run (SonarQube did not come up within 420 s).

## 6. Technology stack, stability, acceptance, regressions

### 6.1 Technology stack

`report/stack.md` (from `check_stack.py`): "No `technology_stack` in build.yaml or project.yaml: not checked." So there are no matches and no mismatches to report; no decision is needed to allow anything. Whether a mismatch blocks is moot: `acceptance.md` marks the stack check as observed, not blocking, and records it as "not measured". For the record, the build profile in `RUN.json` names the stack (Java 21, Spring Boot 4.1.2, Fuseki dataset `vocabulary` per E3, Keycloak per E1, Vue 3 + Vite + TypeScript + PrimeVue unstyled + TailwindCSS per E6/D167, nginx proxy) and `REUSE.md` matches those names and versions, but no project technology stack file existed to check against.

### 6.2 Stability

No unstable scenario. `verification.md` reports 0 unstable scenarios (result changed in the second run), and I compared the final reports with the rerun reports (`tests/work/reports/rerun/api.json`, `rerun/ui.json`): 0 differences, both 344 passed, 1 failed, 7 not run. There is nothing to name, and nothing counts as failed for instability.

### 6.3 Acceptance

The verdict of `acceptance.md` as it stands: **GOOD ENOUGH**, made by the factory alone (no hand fix recorded). The file has no "cannot verify" line, so there is nothing to repeat. Its table:

| Check | Blocking | Result | Detail |
|---|---|---|---|
| regressions | yes | met | 0 of 0 regression scenarios passed |
| server_errors | yes | met | 0 server errors, 20 other fuzz findings |
| criteria | yes | met | 83 of 85 live criteria with a scenario pass all their scenarios (97.6%, minimum 90%); 0 live criteria have no scenario |
| stack | observed | not measured | no technology_stack in project.yaml |
| coverage | observed | not measured | no quality.line_coverage_min |
| interfaces | observed | not measured | no WireMock mappings, no stub journal, no neighbour contract |
| size | observed | not measured | 6445 own lines, 85 criteria, 75.8 lines per criterion, no target |
| runtime_errors | observed | NOT MET | 350 different errors (2664 log lines) and 2 repeated warnings during api, ui, fuzz |
| unstable | observed | met | 0 unstable scenarios |
| security | observed | met | Semgrep 4 (ERROR 1, WARNING 3); gitleaks not run; Opengrep not run; 0 new |

Definition of Done highlights from the same file: "Every acceptance criterion of the story is met" is NOT MET (83 of 85 live criteria pass all their tests); "No known bug comes back" met; "Fuzzing the API causes no server error" met; "No critical or high vulnerability left" met per the security check; static analysis gate, own coverage target and technology stack not checked or not measured; NFRs, bug acceptance, documentation, story acceptance and commit/push are "to confirm" by the architect or product owner.

Known issues, sorted:

1. **Test bug.** "An administrator can use every write operation" (`security_health_routing.feature:118`, AC_SIMPL-18196_AC1, D16, D40) fails because the suite was not updated for D216 (section 3.1). Fix the scenario.
2. **Test bug (harness).** The load step failed: `run.sh load` exit 1, no `reports/load.json`. The locustfile's `LargeUser` calls `self.user.wait_time()` where `wait_time` is an int class attribute (`TypeError: 'int' object is not callable`), which killed the large profile after 1 request. Consequence: the 5 MB create leg of Q1 is unmeasured in this run. Fix the locustfile.
3. **Environment (reporting).** The 6 store-down scenarios passed in the store-down pass (`reports/store-down.json`) but the verification counted them not run because `verify.py` read only `api.json` and `ui.json`. The official numbers understate the pass count by 6.
4. **Spec gap.** SIMPL-18162/AC4 "An internal list error returns 500 with problem details" is `@wip` per D179 because no 500 fault injection is provided. Owner question in section 7 (R-7).
5. **Observed check not met.** runtime_errors: 350 errors and 2 repeated warnings, almost all caused by the fuzz and negative tests on purpose (section 3.3). Observed only, never decides.
6. **Candidate build bugs found by 70c, caught by no scenario**, with severity:
   - Baked-in default store passwords in `application.yaml:52-54` (fallback when the env vars are missing), against D83, E6, SEC-X01, MACH-07. Severity: medium (credential handling; local stack only, but the fallback defeats the decided env-only rule).
   - Fuseki read user holds write rights through the `/data` graph store endpoint (`fuseki/shiro.ini.template`), against the D83 least-privilege claim (ARCH-30). Severity: medium (store isolation).
   - No log record for 401/403 denials and administrative writes (OWT-A09), wider than the D185 deviation records. Severity: low (observability in a local stack; audit relevant in production).
   - D87 physical data model missing (no SHACL shapes, no LDM diagram) and not recorded in `DEVIATIONS.md` (DATA-03, DATA-22 to DATA-25). Severity: low (documentation deliverable).
   - Document drift: `BUILD-LOG.md` says two backend replicas by default while `compose.yaml` runs one; `docs/README.md` carries stale test and coverage numbers. Severity: low.

### 6.4 Regressions

From the verification: regression scenarios **0 passed, 0 failed, 0 not run, of 0**. The register is empty (0 regressions), so no REG id failed and no REG id lacks a scenario. `verification.md` states: "Regressions: all passed. Every live regression has a scenario and passed."

Candidate regressions (build bugs of section 3 not yet in the register): none. Section 3 contains no confirmed build bug: the single failed scenario is a test bug, all 20 fuzz findings are decisions the fuzz list misses or contract problems in the published OpenAPI, and the runtime errors are caused by tests on purpose (with one inferred identification, flagged in section 3.3). The 70c candidate build bugs listed in section 6.3 (default store passwords, `/data` write access, missing audit logs, missing D87 model) are candidates for the register, each with its failing evidence in `design-review.md` rather than a failing scenario.

## 7. New spec gaps

Questions for the owners that steps 20 to 30 did not raise, from the build log, the deviations and the failures. Numbered for step 30 as findings R-nnn:

1. **R-1: 414 and 431 thresholds.** D158 and D178 require the codes but no decision fixes the size thresholds. The build chose 8192 bytes and raised the proxy buffers to 2 MB, with a residual default HTML answer beyond that. What thresholds are decided, and must every input size get problem+json?
2. **R-2: who may read `/v1/openapi.yaml`.** The build made the contract document public like `/v1/health`; no decision says who may read it.
3. **R-3: one or two backend instances by default.** D102 wants the finish line to run with two instances; D92's upload slots are per instance, so with two instances behind the proxy a fifth simultaneous upload does not get the decided 503. The build delivers one instance by default, and `BUILD-LOG.md` still says two. Which is decided, and is the fifth-upload 503 per instance or per deployment?
4. **R-4: pathological multipart bodies under D215.** When part headers contain delimiter-like byte sequences, the raw delimiter count can differ from what the container parses; no decision says which count governs. Which governs?
5. **R-5: trimming.** D37 checks the length "after trimming"; the build stores the trimmed value of description and changelog. Should the stored and returned value be the trimmed or the original text? Related: does a blank external description count as absent (D148), as the build assumes?
6. **R-6: the published contract lags the decisions.** `fuzz-known.yaml` carries 19 decided deviations from `specs/api/vocabulary_openapi-tier1.yaml` (401/403/431 undocumented, integer ranges unstated, additional properties not forbidden, the file typed binary while D9 requires valid Turtle). When will the published contract be updated to the decided behaviour, or should the decisions be folded back into the contract? The fuzz findings of section 3.2 all trace back to this lag.
7. **R-7: 500 fault injection for SIMPL-18162/AC4.** D179 keeps the criterion `@wip` because no mechanism exists to trigger an internal error. What mechanism may tests use?

## 8. Compared with earlier runs

`RUN.json` names these earlier runs in `compare_with`, and the baseline of this run is vischg1 (verdict GOOD ENOUGH, this run is patch round 2 from it):

| Run | Result as recorded in RUN.json | Notes recorded there |
|---|---|---|
| run13 (21 Nov 2026) | 551 of 552 cases | Q1 missed once (list p95 347 ms), axe 0 violations, 1 build bug (D76 multipart limit, now D169) |
| run12 (20 Nov 2026) | 466 of 470 cases | Q1 met (list p95 280 ms), 2 build bugs (D158, D52/D76) and 1 test bug |
| run11 (20 Nov 2026) | 547 of 549 cases | after the API rerun (harness tag defect), Q1 met, 1 build bug (D18) |
| run10 (20 Nov 2026) | 527 of 530 cases | two backends, 3 build bugs (D121 drops one) |
| run9 (19 Nov 2026) | 476 of 479 cases | Q1 met at the D99 load, 2 UI failures (D100, D101) |
| run8 (19 Nov 2026) | 463 of 465 cases | 1 UI failure on the report role (D90), Q1 throughput missed (D99) |
| run7 (19 Nov 2026) | 420 of 424 cases | Q1 met at Q4 design load, design review gaps now decided (D82 to D87) |
| run6 (19 Nov 2026) | 428 of 432 cases | first orchestrated run, failures at the 5 MB store write (D71) |
| run5 (18 Nov 2026) | 463 of 468 cases | Spring Boot 4.1.2, 0 CRITICAL in own targets |
| run4 (17 Nov 2026) | 379 of 386 scenarios | Trivy 17 CRITICAL |
| run1 (27 Oct 2026) | 74 of 74 API and 22 of 22 UI scenarios | own suite |

This run (vischg2, 30 Dec 2026): 344 passed, 1 failed, 7 not run, of 352 scenarios in the verification view; 350 passed, 1 failed, 1 not run, of 352 when the store-down pass is counted. 0 confirmed build bugs in the final verification, 1 test bug, 0 CRITICAL vulnerabilities, fuzz 0 server errors, acceptance GOOD ENOUGH, same verdict as the baseline vischg1.

The suite sizes differ between runs (this run's suite is the locked msds1 suite plus the benchmark scenarios and the change 1 and change 2 scenarios, 352 scenarios in total), so the raw counts are not directly comparable. The trend that is comparable: earlier runs each closed with 1 to 3 build bugs; this run closes with none confirmed by a scenario, one suite scenario that contradicts decision D216, and a set of candidate build issues from the design review that no scenario catches.

===

## AI use

Added by the engine (pipeline/run.py), not by an agent. Classification provisional, to confirm against the AI@EC risk-level guidance.

- EU AI Act tier of the system built: minimal
- Data level fed to AI: 1 (Publicly available (PA))
- Providers: mistral-api (external-corporate), ollama-cloud (external-corporate)
- Models used by the agent steps: mistral/mistral-5-flash, ollama-cloud/glm-5.3-flash, taken over
- Confirmed by: Barry Nauta, 9 Dec 2026
- Last human eye: this report and the build are AI output until a person has checked them (CNECT condition 6).

© European Union 2026. Some content was created using OpenCode (models mistral/mistral-5-flash, ollama-cloud/glm-5.3-flash, taken over).

## Effort

Added by the engine (pipeline/effort.py), not by an agent. People log their own hours (`./factory effort`); the machine's time and cost come from RUN.json.

- People, specifications (shared by every run of the component): 0 h in 0 entries
- People, this run: 0 h in 0 entries
- Machine, this run: 2.2 h of step time, agent cost 0.30 USD (plus Ollama Cloud tokens, billed by Ollama)
- Baseline without the factory: none in build.yaml (effort_baseline), so no ratio
- Note: nobody logged hours for this component; the people lines read 0 for that reason, not because nobody worked
