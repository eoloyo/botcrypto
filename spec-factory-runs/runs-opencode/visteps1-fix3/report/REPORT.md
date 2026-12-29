# Build report: Simpl-Open vocabulary-manager, run visteps1

## 1. In short

What was built: the vocabulary-manager component from the Simpl-Open specs. A Spring Boot 4.1.2 backend on Java 21, a Vue 3 + Vite + TypeScript UI with PrimeVue unstyled and TailwindCSS (E6, D167), an nginx proxy, Keycloak 26.8.4 with the realm of E1, and an Apache Jena Fuseki 6.4.0 store (E3), started with `bash stack.sh up` on ports 8196 (api), 4433 (ui), 8193 (keycloak) and 8199 (store down). The suite is the locked suite of run msds1 plus 3 extra scenarios, 329 scenarios in total.

Score: 321 passed, 1 failed, 7 not run, of 329 scenarios. 84 of 85 live criteria pass all their scenarios and 85 of 85 have a scenario. The acceptance verdict is GOOD ENOUGH. Fuzzing caused 0 server errors. The independent Trivy scan finds 0 CRITICAL in everything the stack runs; 40 HIGH remain, each with a reason (39 in own images, 1 in Keycloak).

What it means: the build implements the decided behaviour almost completely. The one failure is a dispute about what "more than 64 parts" means when parts with an empty name are present (D52 and D169 against D121), not a proven build bug. The main open risks are design review findings that no test caught: request bodies are buffered fully before the size check, default store passwords are compiled into the jar, and the backend container runs as root. The pipeline load step failed on a locustfile bug, so the 5 MB new-version load target was not measured in the final run.

## 2. Results

Overall: 321 passed, 1 failed, 7 not run, of 329 scenarios (verification.md, step 70a).

Note on the 7 not run: 6 of them (store_down.feature) passed in the dedicated store-down run against port 8199 (tests/work/reports/store-down.json: 6 passed, 0 failed, 0 not run, of 6). The verification counts only api.json and ui.json, so it lists them as not run. The 7th is the @wip scenario of SIMPL-18162/AC4 (D179: no 500 fault injection is provided).

Per feature (final reports api.json + ui.json):

| Feature | Passed | Failed | Not run | Total |
|---|---|---|---|---|
| bp02b_extra.feature | 3 | 0 | 0 | 3 |
| external_vocabularies.feature | 33 | 0 | 0 | 33 |
| limits.feature | 23 | 1 | 0 | 24 |
| security_health_routing.feature | 91 | 0 | 0 | 91 |
| status_access_external_ui.feature | 16 | 0 | 0 | 16 |
| store_down.feature | 0 | 0 | 6 | 6 |
| validation.feature | 33 | 0 | 0 | 33 |
| vocabulary_creation.feature | 13 | 0 | 0 | 13 |
| vocabulary_forms_ui.feature | 21 | 0 | 0 | 21 |
| vocabulary_list_ui.feature | 14 | 0 | 0 | 14 |
| vocabulary_queries.feature | 52 | 0 | 1 | 53 |
| vocabulary_versions.feature | 22 | 0 | 0 | 22 |
| **Total** | **321** | **1** | **7** | **329** |

API features together: 270 passed, 1 failed, 7 not run, of 278. UI features together: 51 passed, 0 failed, 0 not run, of 51.

Per tag kind (a scenario with several tags counts once in each kind; computed from the final reports):

| Tag kind | Passed | Failed | Not run | Total |
|---|---|---|---|---|
| decision (D and E ids) | 321 | 1 | 7 | 329 |
| rule (API-, BLG-, NFR-, SEC-, DDD-, MACH-, OWA- tags) | 222 | 1 | 6 | 229 |
| negative | 209 | 1 | 7 | 217 |
| criterion (SIMPL- and AC_SIMPL- tags) | 127 | 0 | 1 | 128 |
| quality (Q ids) | 53 | 1 | 0 | 54 |
| store-down | 0 | 0 | 6 | 6 |
| wip | 0 | 0 | 1 | 1 |

The suite's own COVERAGE.md counts tag occurrences with its own rules and gives slightly different totals (criterion 126, decision 326, quality 54, rule 269, negative 216, ui 51, wip 1, store-down 6). The pass/fail split above is computed from the final reports and matches verification.json exactly on the overall numbers.

Criteria: 85 of 85 live criteria have a scenario; 84 of 85 pass all their scenarios. The one not passing is SIMPL-18162/AC4, whose only scenario is @wip and not run.

Decisions: 167 of 224 decisions have a scenario; 157 of 224 pass all their scenarios. The 10 decisions whose scenarios are not all passing: D52, D169 and Q2 (the one failed scenario), D179 (the wip scenario), and D17, D44, D48, D103, D134, D162 (their store-down scenarios are counted not run by the verification but passed in the dedicated store-down run).

Rules: 20 rules tested. Only two rules have a failure, both from the same scenario: BLG-err-problem (188 passed, 1 failed, 5 not run, of 194) and NFR-04 (42 passed, 1 failed, 0 not run, of 43). BLG-err-sanit has 0 passed, 0 failed, 2 not run, of 2 (store-down scenarios); NFR-07 has 1 passed, 0 failed, 2 not run, of 3; MACH-08 has 1 passed, 0 failed, 1 not run, of 2.

## 3. Failures

### 3.1 The failing scenario

**More than 64 parts returns one body issue before unknown-field checks** (limits.feature, tags D52 D169 Q2 NFR-04 negative BLG-err-problem).

The scenario sends 4 named form fields, one file part and 60 parts with an empty name (65 parts as sent), plus an unknown field, and expects one issue in "body" named "body". The build answered one issue named "unknown" (the D52 unknown-field check).

Cause: the servlet container ignores the 60 empty-name parts, so it parses 5 parts. D121 says a part with an empty name is dropped and "the request is judged without it", and forbids an own multipart parser, so the build cannot count the raw sent parts. The code writer verified live in six request shapes that 65 named parts do get the decided body issue (FIX-ROUND.md, answer of the code writer).

Sorted as: **spec gap** (ambiguous decision). D52, D169 and D110 say that more than 64 parts gives the body issue, but no decision says whether the count is the parts as sent or the parts the container parses after D121 drops empty-named parts. The scenario reads the raw count, the build reads the parsed count. Both sides had all the decisions available, so this is not a reading gap on either side. The question for the owner is R-001 (section 7). The code writer left the build unchanged in three rounds and holds that it is not a build bug; the failure was already present before the fix round and the fix round left it for this reason.

### 3.2 Fuzz findings (fuzz-summary.md)

Schemathesis against the published contract `specs/api/vocabulary_openapi-tier1.yaml`, 30 examples per operation, seed 1: 20 operations, 27 failed checks, 3 explained by a decision, 24 findings, 0 server errors. None of the 24 findings is a build bug. The causes are contract problems in the published OpenAPI (it lags the decisions) or decisions that the fuzz list (fuzz-known.yaml) misses. One spec gap survives: the 414/431 threshold (R-002).

Note on step 45: this run has no `tests/review/SUITE-REVIEW.md`. The suite was taken over locked from run msds1 plus 3 scenarios (RUN.json: write_tests from_reference msds1; suite_seal history "locked suite of msds1 unchanged, plus extra.feature (3 scenarios)"; the review step took 0 seconds). I therefore cannot say whether step 45 flagged any of these scenarios and the test writer kept them.

| # | Operation, check, answer | Cause |
|---|---|---|
| 1 | POST /external-vocabularies, ST201, 413 "multipart larger than 6 MB" | Decision the fuzz list misses: the decided check order (D51, D76, D169) answers the size limit before body shape. fuzz-known.yaml lists the 413 (D15, D76) but not the order, so the schema-violating request still flags. Not a build bug. |
| 2 | POST /vocabularies, ST201, 413 same | Same cause as #1. |
| 3 | POST /vocabularies/{name}/versions, ST201, 413 same | Same cause as #1. |
| 4 | POST /external-vocabularies/content, ST202, 400 "Unknown field '…'" | Contract problem in the published OpenAPI: it does not forbid the field; the rejection is decided (D52, D79, D21) and listed in fuzz-known.yaml, but the entry was not matched as explained. Not a build bug. |
| 5 | PATCH /vocabularies/{name}, ST202, 400 "Unknown field ''." | Same cause as #4 (empty field name rejected per D52). |
| 6 | POST /vocabularies/searches, ST202, 400 "The version must be…" | The fuzzer sent version 9223372036854775808 (2^63). Before fix round 3 this input caused a 500 (a real build bug, now fixed); it now answers 400 with the D91 issue. The published contract types version as a plain integer without the decided int32 range (D91, D112; D203 records the contract delta). Contract problem plus a decision the fuzz list misses (D91 is not in fuzz-known.yaml). |
| 7 | POST /vocabularies/{name}/versions, ST202, 400 "The field 'descripti…'" | Contract problem: no maxLength in the published contract; the 1000 character limit is decided (D37) and listed in fuzz-known.yaml. Not a build bug. |
| 8 | GET /content/{name}/versions/{version}, ST202, 400 "The path value '9223…'" | Contract problem plus decision miss: path version outside the decided int32 range (D91, D112, D49); the contract states no maximum. Not a build bug. |
| 9 | GET /vocabularies/{name}/versions/{version}, ST202, 400 same | Same cause as #8. |
| 10 | PATCH /vocabularies/{name}/versions/{version}, ST202, 400 same | Same cause as #8. |
| 11 | GET /external-vocabularies, ST202, 400 "The value '922337203…'" | Contract problem plus decision miss: page/pageSize outside the decided int32 range (D22, D59, D91); the contract states no maximum. Not a build bug. |
| 12 | GET /vocabularies, ST202, 400 "The value '262425974…'" | Same cause as #11. |
| 13 | GET /vocabularies/{name}/versions, ST202, 400 "The value '922337203…'" | Same cause as #11. |
| 14 | Stateful tests, ST202, 400 "The array 'namespace…'" | Search array rule decided (D38, D68, D137, D182); D38 is listed in fuzz-known.yaml. Contract problem in the published OpenAPI. Not a build bug. |
| 15 | Stateful tests, ST201, 414 "The request URL is too long" | Decision the fuzz list misses: 414 for a too-long URL is decided (D158, D178) but not in fuzz-known.yaml. The threshold (8192 bytes) is the build's choice because no decision fixes a number: spec gap R-002. |
| 16 | Stateful tests, ST103, 414 same | Same cause as #15 (undocumented status in the published contract). |
| 17 to 24 | ST103, 401 "The request requires a valid bearer token" on POST /vocabularies, POST /vocabularies/{name}/versions, GET /content/{name}, GET /content/{name}/versions/{version} and 4 stateful operations | Contract problem in the published OpenAPI: it documents no 401 response; the 401 is decided (D17, E1) and fuzz-known.yaml lists D17 for exactly this, yet the summary left these 8 as findings, so the known-list matching did not catch them. Not a build bug. |

The 3 checks explained by a decision (D9 twice, D19 once) are correctly explained. The one real build bug the fuzzing found earlier in this run (the overflow 500 on searches, finding #6) was fixed in fix round 3 before this fuzz run; this run confirms the fix, because the same input now gets 400 and server errors are 0.

### 3.3 Runtime errors (runtime-errors.md)

Step 70 read 80630 log lines over the api, ui and fuzz windows. Its summary lists 259 error kinds (1799 lines) and 2 repeated warnings; `partly_read` and `not_read` are empty, so the windows were read in full by step 70. I read the step 70 summary and its json, not the raw service logs.

- 258 of the 259 error kinds are backend Jena RIOT parser errors ("riot: …"), 1798 lines, almost all during fuzz. By family: "Out of place" token 199 kinds / 1553 lines; "Failed to find a prefix name or keyword" 36 kinds / 194 lines; "Broken token" 6 kinds / 16 lines; "Unrecognized keyword" 6 kinds / 11 lines; "Undefined prefix" 3 kinds / 6 lines; "Broken IRI" 2 kinds / 3 lines; "Not a valid token for an RDF term" 2 kinds / 3 lines; "Not implemented (formulae, graph literals)" 1 kind / 7 lines; "Unrecognized directive" 1 kind / 3 lines; "Illegal escape sequence" 1 kind / 1 line; "Unterminated list" 1 kind / 1 line. Cause: the fuzz on purpose. Schemathesis uploads random bytes as the vocabulary file; D9 requires Turtle validation, the parser logs each failure at error level, and the API answers the decided 400 (fuzz server errors: 0). Not a build bug.
- 3 riot lines during api ("Out of place: [KEYWORD:this]" once, "Undefined prefix:" twice). Cause: tests on purpose, by content match: invalid Turtle is uploaded only in the negative scenarios of validation.feature ("Invalid Turtle returns one located syntax error and stores nothing", "A zero-byte file passes field shape but fails S6" and the S1 to S5 scenarios). The summary does not tie log lines to scenarios, so this attribution is an inference, not a proven link.
- 1 proxy 5xx during api (one anonymized nginx access line). Cause: unknown. No scenario failed with a 5xx and the fuzz reported 0 server errors; I cannot name a scenario or the code for it. Candidate to investigate.
- Repeated warning, backend, 661 times during fuzz: "riot: Unicode replacement character U+FFFD in prefixed name". Cause: the fuzz on purpose (the same invalid uploads as above).
- Repeated warning, keycloak, 389 times (api 265, ui 124): "Client … has … switch enabled. This client switch is deprecated" (full-scope-allowed). Cause: the E1 test realm configuration. The vocabulary-tests clients carry the deprecated switch and Keycloak logs it on every token request. Not a build bug; no scenario fails because of it.

## 4. Traceability

- Live criteria with a passing scenario: 84 of 85 (98.8%).
- Live criteria with a scenario at all: 85 of 85 (100%).
- Live criteria with code according to the build's TRACEABILITY.md: 85 of 85. I checked each of the 85 criterion ids against the story rows of TRACEABILITY.md section 2; every one names backend or UI code and tests.
- Criteria with nothing: none. The one criterion without a passing scenario is SIMPL-18162/AC4: its scenario is @wip and not run (D179 gives no 500 fault injection); TRACEABILITY.md maps it to error/GlobalExceptionHandler.java with GlobalExceptionHandlerTest.
- Decisions: 167 of 224 have a scenario; 157 of 224 pass all their scenarios. The 57 decisions without a scenario are build inspection, deployment, documentation, load or operational items, and COVERAGE.md gives a reason for each (among them D2, D45, D61, E3, E6, Q3, Q4, Q5, D80, D81, D83, D85, D87 to D99, D102, D104 to D107, D117, D120, D124, D129, D131, D135, D136, D152, D156, D157, D167, D170, D173 to D176, D183, D185 to D191, D193, D194, D201, D202, D206, D207).

## 5. Quality of the build

### Quality targets (Q decisions)

`reports/load.json` was not written: the pipeline load step failed (see Q1). The measured values below come from the suite's own load reports (tests/work/reports/load-throughput.json and load-large.json, written 2026-12-29 12:35 and 12:36) and the other reports.

| Target | Target value | Measured value | Verdict |
|---|---|---|---|
| Q1 performance | reads p95 at most 300 ms; create or new version p95 at most 3 s up to 1 MB and at most 30 s at 5 MB (D71); 20 reads/s and 1 write/s sustained | load-throughput.json (300 s, 20 users, seeded store): all 14 operations within target, 0 errors, achieved 19.93 of 20 reads/s and 0.999 of 1 write/s; GET /vocabularies p95 270 ms, POST /vocabularies/searches p95 97 ms, creates p95 160 ms, new versions p95 170 ms. load-large.json: 5 MB create p95 8255 ms against 30 s (met); the 5 MB new-version task ran 0 requests (error rate 1.0) because the locustfile crashed | Met for reads, throughput and the 5 MB create per the suite's own reports. The 5 MB new-version p95 was not measured in the final load run (QUALITY.md measured 10.0 s for the 5 MB create earlier). The load step failure is a test harness bug, not a build bug |
| Q2 limits | every decided limit enforced with its decided error | 43 passed, 1 failed, 0 not run, of 44 Q2-tagged scenarios. The build's own check scripts (QUALITY.md cites /tmp/apitest.py with 129 checks and /tmp/edgetest.py with 30 checks) are not part of the delivery | Not fully met: the one failure is the disputed 64-part scenario (section 3.1). All other limit scenarios pass |
| Q3 availability, backup, restore | backup, restore, RTO 30 min, RPO 24 h | Not measured by the suite; no scenario covers Q3 (D191: availability is not measured in a factory build). QUALITY.md reports manual proof: backup and restore round trip with 627 triples before and after, refusal path tested, compaction from 416080910 to 340582557 bytes | Not measured by the verification. NFR-13 asks for target, measured value and verdict; QUALITY.md gives them from manual tests only |
| Q4 design load | 1000 vocabularies with 20 versions each, 20 concurrent users | load-throughput.json ran 20 concurrent users for 300 s against the seeded store, all operation targets met (targets_met true) | Met per the suite's load report |
| Q5 maintainability, coverage, scans | no HIGH or CRITICAL in own images and dependencies; coverage gates 80% line, 60% branch | trivy fs on work/: 0 HIGH, 0 CRITICAL. Own images: 39 HIGH, 0 CRITICAL (backend 2, proxy 9, ui 9, fuseki 19); keycloak 1 HIGH; each with a reason in SECURITY-SCAN.md; the independent scan-summary.md confirms the same counts. Backend: 379 tests, 0 failures, JaCoCo 97.69% line (2620 of 2682) and 93.52% branch (1140 of 1219) | Met as scoped by D175 (remaining HIGH with a reason do not fail Q5); the shortfall is recorded in DEVIATIONS.md. Mutation score: not measured |
| Q6 accessibility | WCAG 2.1 AA | axe-core 0 violations on 6 pages (tests/work/reports/axe.json); keyboard and dialog scenarios passed (16 passed, 0 failed, 0 not run, of 16 in status_access_external_ui.feature, including "The status dialog is operable by keyboard" and "Cancelling a status dialog sends no request") | Met. COVERAGE.md records an earlier observation that the D209 dialog focus stayed on Close; the final scenarios pass and the build log says the focus lands on Cancel (see R-008) |

NFR-13: the design review judges NFR-13 met, because QUALITY.md gives target, measured value and verdict for Q1 to Q6. The engine's own coverage check was not run (no `quality.line_coverage_min` in build.yaml or project.yaml), and the load step failure means the Q1 evidence rests on the suite's own reports rather than on the pipeline's load.json.

### Reuse (REUSE.md and the 70c verdicts on REUSE-)

REUSE.md covers every E6 capability with a product, version and reason. The 70c verdicts: REUSE-01 met (Nimbus for tokens, Shiro for the store, keycloak-js in the UI, no own crypto); REUSE-02 partly (Jena RIOT parses Turtle, but the build re-parses the Turtle text with regex for prefixes and blank labels in TurtleDocument.java and parses the query string by hand in ApiSupport.java, both to meet decided behaviours); REUSE-03 met (Fuseki and Keycloak as products in containers); REUSE-04 met (HTTP with OpenAPI, OIDC, JSON, RFC 9457 problem+json); REUSE-05 met (catalogue check per capability); REUSE-06 met (nine named patterns, each mapped to a real problem); REUSE-07 met with one false detail (the stop_grace_period claim at REUSE.md:42, see below); REUSE-09 met (the own Fuseki image deletes one unused Silk jar under the owner decision of 2026-12-29, recorded in DEVIATIONS.md with proofs in SECURITY-SCAN.md 3.4). REUSE-08 was not in the 70c review list.

### Main 70c findings and disagreements

Verdict counts: MUST rules (58): 41 met, 11 partly, 1 not met, 5 not applicable. SHOULD rules (102): 56 met, 15 partly, 0 not met, 31 not applicable. The only MUST "not met" is CODE-11 (concrete collaborators), recorded as the decided deviation D135.

Five main findings:
1. Request bodies are fully buffered before the size check (ApiSupport.readBody, ApiSupport.java:150-156); only the proxy's 7 MB `client_max_body_size` protects the service. Anything reaching the backend directly can exhaust memory.
2. Default store credentials are compiled into the jar (`read-password: ${STORE_READ_PASSWORD:read-secret}`, application.yaml:52-54); a missing environment variable does not stop start-up (MACH-07, SEC-X01).
3. The backend container runs as root (no USER in backend/Dockerfile; fuseki runs as 9008).
4. The build's own documents contain claims that are not true: REUSE.md:42 and QUALITY.md:142-143 name "compose stop_grace_period", which compose.yaml does not set; README says 370 tests and 98.1% line coverage while QUALITY.md says 379 and 97.69%.
5. No data-model diagrams are delivered (the store model is a prose table in docs/architecture.md:55-81) and the Q2 limit verification used scripts in /tmp that are not part of the delivery (QUALITY.md:54-55).

Disagreements with the build's documents: the stop_grace_period claim is false (the graceful shutdown comes from `server.shutdown: graceful` and the Spring lifecycle timeout, which are real); the README and QUALITY.md numbers disagree (the delivered artefacts show 379 tests, 97.69% line, 93.52% branch, 98.14% instruction, which I read from jacoco.xml and the surefire reports; QUALITY.md is the closer document, README labels the instruction figure as "line"); QUALITY.md:54-55 cites /tmp scripts a reviewer cannot re-run; DEVIATIONS.md reports its rule list as complete but misses MACH-07 and SEC-X01 (the compiled default passwords) and does not list OWT-A09 and OWASP-10, which 70c finds partly met (401/403 and 400 rejections leave no log line, only metrics counters).

Strengths the evidence supports: parameterised SPARQL with LIMIT everywhere, conditional writes with receipts, circuit breakers with real half-open probes, default deny with one explicit operation table, and a real threat model (THREATS.md).

### Own test coverage

Backend: 379 tests, 0 failures (surefire reports), JaCoCo 97.69% line (2620 of 2682), 93.52% branch (1140 of 1219), 98.14% instruction; gates 80% line and 60% branch met; Spotless clean. UI: 124 Vitest tests in 17 files, ESLint and Prettier clean, Vite build green. Mutation score: not measured. The engine's coverage check: not checked (no `quality.line_coverage_min` in build.yaml or project.yaml).

### Deviations from the rules (rule ids)

From DEVIATIONS.md: API-46 (problem type URNs, decided by D48); CODE-21, CODE-52, SEC-11 (log format and shipping, decided by D105); CODE-11 (interfaces, decided by D135); OWT-A07 part (failed-token limiting, decided by D164); the platform MUST rules on TLS in transit, encryption at rest and alerting (deferred by D185); D83 part (store users can also compact, decided by D193); Q5 own images (39 HIGH remain, scoped by D175); REUSE-09 and D175 (own store image with the unused Silk jar removed, owner decision of 2026-12-29); D94 trace context part (own filter instead of Micrometer Tracing); D166 (allowTrace=true so TRACE reaches the service's own 405); D158 and D178 residual (one header over 2 MB at a proxy or a request head over 8 MB at the backend still gets the server's default HTML answer). Added by 70c, not listed in DEVIATIONS.md: MACH-07 and SEC-X01 (compiled default store passwords), OWT-A09 and OWASP-10 (security events only in metrics, no log lines).

### Scan results (scan-summary.md against SECURITY-SCAN.md)

Independent Trivy scan, HIGH and CRITICAL only, 2026-12-29T12:06:36:

| Target | CRITICAL | HIGH | What the build's SECURITY-SCAN.md says |
|---|---|---|---|
| deps (trivy fs on work/) | 0 | 0 | Matches. Was 1 CRITICAL (CVE-2026-118028, Tomcat 11.0.27) before the fix; fixed by overriding Tomcat to 11.0.29 |
| quay.io/keycloak/keycloak:26.8.4 | 0 | 1 | Matches. CVE-2026-91403 listed with reason (no fixed version, newest patch release per D175) |
| secoresearch/fuseki:6.4.0 (pinned E3 base) | 21 | 51 | The stack no longer runs this image. The build's own image deletes the unused Silk jar that carried all 21 CRITICAL and 32 Java HIGH; the base itself still scans 21/51 and is still used as a throwaway Testcontainer fixture in VocabularyRepositoryTest (noted in SECURITY-SCAN.md 3.4) |
| vm-factory-run14-msds1-backend:1.0.0 | 0 | 2 | Matches. CVE-2026-150246 (login/passwd) listed with reason |
| vm-factory-run14-msds1-fuseki:1.0.0 (own) | 0 | 19 | Matches. Alpine os packages of the pinned base, reasons in section 3.4 |
| vm-factory-run14-msds1-proxy:1.0.0 | 0 | 9 | Matches. 3 busybox CVEs, reasons given |
| vm-factory-run14-msds1-ui:1.0.0 | 0 | 9 | Matches. Same 3 busybox CVEs, reasons given |

Semgrep: 4 findings (ERROR 1, WARNING 3), 0 new since the start of the cycle, unchanged across the fix round. gleaks not run; Opengrep not run. Sonar not run (SonarQube did not come up within 420 s). The finish line item "HIGH and CRITICAL fixed or listed with a reason in SECURITY-SCAN.md" is met for every image the stack runs: 0 CRITICAL everywhere, and all 40 remaining HIGH are listed with reasons. The 21 CRITICAL of the pinned base image are gone from the running stack but still present in the base image itself.

## 6. Technology stack, stability, acceptance, regressions

### Technology stack

report/stack.md says: "No `technology_stack` in build.yaml or project.yaml: not checked." So check_stack.py had no reference to check against and no match or mismatch can be reported. acceptance.md lists the stack check as observed, not measured; by default the stack check is observed, not blocking. The build declares in REUSE.md and compose.yaml: Spring Boot 4.1.2 on Java 21 (eclipse-temurin:21-jre), Fuseki 6.4.0 (E3), Keycloak 26.8.4 (E1), Vue 3.5.48 + Vite 6.4.6 + PrimeVue 4.5.5 unstyled + TailwindCSS 3.4.19 (E6, D167), nginx proxies. These match the build profile stack named in RUN.json. Assumption I relied on: I could not run the stack check against a project technology stack because none is declared in project.yaml.

### Stability

No unstable scenarios. verification.md lists 0 unstable scenarios (result changed in the second run; such a scenario counts as failed), and verification.json has `unstable_scenarios: []`. I confirmed this against the second run reports (tests/work/reports/rerun/, 2026-12-29 12:04 to 12:05): 321 passed, 1 failed (the same limits scenario), 7 not run, of 329, identical to the first run. No scenario changed result, so there is no per-scenario cause to name.

### Acceptance

The verdict of acceptance.md as it stands: **GOOD ENOUGH.** Made by the factory alone (no hand fix recorded). acceptance.md has no "cannot verify" line. Its table:

| Check | Blocking | Result | Detail |
|---|---|---|---|
| regressions | yes | met | 0 of 0 regression scenarios passed |
| server_errors | yes | met | 0 server errors, 24 other fuzz findings |
| criteria | yes | met | 84 of 85 live criteria with a scenario pass all their scenarios (98.8%, minimum 90%); 0 live criteria have no scenario |
| stack | observed | not measured | technology stack: not checked (no technology_stack in project.yaml) |
| coverage | observed | not measured | own line coverage: not checked (no quality.line_coverage_min) |
| interfaces | observed | not measured | no WireMock mappings, no stub journal read and no neighbour contract in the input |
| size | observed | not measured | 6169 own lines, 85 criteria, 72.6 lines per criterion (no target, reported only) |
| runtime_errors | observed | NOT MET | 259 different errors (1799 log lines) and 2 repeated warnings in the service logs during api, ui, fuzz |
| unstable | observed | met | 0 unstable scenarios |
| security | observed | met | Semgrep 4 (ERROR 1, WARNING 3); gitleaks not run; Opengrep not run; 0 new since the start of the cycle |

Known issues, sorted:

1. **Spec gap.** The 64-part scenario failure (section 3.1): D52/D169/D110 against D121. Question R-001.
2. **Build bug, severity medium.** Request bodies are buffered fully before the size check (70c finding 1, ApiSupport.readBody:150-156). No test caught it; only the proxy's 7 MB cap protects the service. Candidate regression, see below.
3. **Build bug, severity medium.** Default store credentials compiled into the jar (70c finding 2, application.yaml:52-54; MACH-07, SEC-X01). A missing environment variable does not stop start-up. Not listed in DEVIATIONS.md. Candidate regression.
4. **Build bug, severity low.** The backend container runs as root (70c finding 3, no USER in backend/Dockerfile). Candidate regression.
5. **Test bug (harness).** The pipeline load step failed: the locustfile LargeUser calls `self.user.wait_time()` as a method and gets "TypeError: 'int' object is not callable"; run.sh exited 1 and wrote no reports/load.json; the 5 MB new-version load task ran 0 requests. This is the test harness, not the build.
6. **Build documentation bug, severity low.** The stop_grace_period claim is false (REUSE.md:42, QUALITY.md:142); README (370 tests, 98.1%) and QUALITY.md (379 tests, 97.69%) disagree; the delivered artefacts show 379 tests, 97.69% line, 93.52% branch, 98.14% instruction; the Q2 evidence scripts live in /tmp and are not delivered.
7. **Environment (observed check not met).** runtime_errors NOT MET: 259 error kinds, almost all caused by the fuzz on purpose (section 3.3).
8. **Unknown.** The single proxy 5xx during the api run (section 3.3). No scenario or code explains it yet.
9. **Accepted deviation, not a new issue.** 40 HIGH remain in the images with reasons (D175); 0 CRITICAL in everything the stack runs.

### Regressions

From the verification: regression scenarios 0 passed, 0 failed, 0 not run, of 0. The register is empty (the input had no regression register, COVERAGE.md). No REG id failed. No REG id is without a scenario, because there are no REG ids at all.

Build bugs of section 3 that are not yet in the register, as candidate regressions:

1. **Search overflow 500 (fixed in fix round 3, worth a register entry).** Failing probe: POST /v1/vocabularies/searches with `{"items": [{"name": "HealthcareVocabulary", "version": 9223372036854775808}]}` answered 500 (Jackson 3 parses the out-of-long-range integer as a BigInteger node and `longValue()` threw in SearchController). Right behaviour: 400 with the D91 issue named `items[0].version`. Fixed and verified live twice; the fuzz run confirms 0 server errors. No suite scenario covers out-of-long-range JSON integers, so a scenario is worth adding. Severity was high (client input could cause a 5xx).
2. **Unbounded buffering before the 413 checks (open).** No failing scenario; found by the design review. Right behaviour: reject at the decided limit without reading the whole body, so the backend enforces 413 itself instead of relying on the proxy's 7 MB cap. Severity medium.
3. **Compiled default store credentials (open).** Right behaviour: no default in application.yaml; fail fast at start-up when the environment variable is absent. Severity medium.
4. **Backend runs as root (open).** Right behaviour: a non-root USER in backend/Dockerfile, like the fuseki uid 9008. Severity low.

Also fixed inside this run before the final verification, in case the register should record them: the Accept ";" split 500 and the PATCH array-status 500 (repair round 2), the compaction script that grew the store (deleteOld default), and the Q1 miss at the D99 seed (search and list queries).

## 7. New spec gaps

Questions for the owners that steps 20 to 30 did not raise, from the build log, the suite findings and the failures. They go back into step 30 as findings R-nnn.

- **R-001.** When a request carries more than 64 parts as sent but 64 or fewer after the container drops the parts with an empty name (D121), which answer is decided: the D169/D110 body issue (raw count) or the D52 unknown-field issue (parsed count)? And may the build count the raw sent parts itself, given that D121 forbids an own multipart parser? (From the failing scenario in section 3.1.)
- **R-002.** What numeric threshold is decided for "URL too long" (414) and "headers too large" (431)? D158 and D178 require the codes but no decision fixes a number; the build chose 8192 bytes and raised the proxy buffers to 2 MB, and beyond those limits the server's default HTML answer still appears instead of problem+json. Should every rejection be problem+json even beyond the proxy buffer limits?
- **R-003.** SIMPL-18184/AC2 says a deprecated reference blocks creation, but D11 and D47 require a non-blocking warning. The suite follows the later decisions. Should the story text be updated to the warning behaviour? (COVERAGE.md finding.)
- **R-004.** D65 asks for IRIs in angle brackets in the S1 to S5 locations. The S4 response and its validation report omit the angle brackets. Does the D65 location format apply to the S4 report lines too? (COVERAGE.md finding.)
- **R-005.** D72 and D114: after a failed status change the UI shows the decided 404 text but omits the problem detail from the alert. Should the alert carry the problem detail? (COVERAGE.md finding.)
- **R-006.** Who may read `GET /v1/openapi.yaml`? The build made it public like /v1/health; no decision says who may read the contract document. (BUILD-LOG assumption.)
- **R-007.** D92 limits one backend instance to 4 simultaneous large uploads. The build applies the slot limit only to POST /vocabularies and POST /vocabularies/{name}/versions (the literal reading); external registration uploads are unslotted. Should the slot limit cover external vocabulary uploads too? (BUILD-LOG assumption.)
- **R-008.** D209 and the initial focus of the status dialog: the suite record (COVERAGE.md) says the focus stays on the modal Close button, contrary to the decided Cancel; the build log and QUALITY.md say the focus lands on Cancel after the repair, and the final scenarios pass. Which control should have focus when the dialog opens?
- **R-009.** Should the published tier 1 contract document the decided error responses (401, 413, 414, 431) and the decided integer ranges (int32, D91/D112/D203), so that contract-based fuzzing stops flagging decided behaviour as findings? Today 21 of the 24 fuzz findings are exactly this lag.

## 8. Compared with earlier runs

RUN.json names these earlier runs (all vocabulary-manager):

| Run | Date | Result | Notes |
|---|---|---|---|
| run13 | 21 Nov 2026 | 551 of 552 cases | Q1 missed once (list p95 347 ms), axe 0 violations, 1 build bug (D76 multipart limit, now D169) |
| run12 | 20 Nov 2026 | 466 of 470 cases | engine reran the API suite by itself, Q1 met (list p95 280 ms), axe 0, 2 build bugs (D158, D52/D76) and 1 test bug |
| run11 | 20 Nov 2026 | 547 of 549 cases | after the API rerun (harness tag defect), Q1 met, axe 0, 1 build bug (D18) |
| run10 | 20 Nov 2026 | 527 of 530 cases | two backends, 3 build bugs (D121 drops one) |
| run9 | 19 Nov 2026 | 476 of 479 cases | Q1 met at the D99 load, 2 UI failures (D100, D101) |
| run8 | 19 Nov 2026 | 463 of 465 cases | 1 UI failure on the report role (D90), Q1 throughput missed (D99) |
| run7 | 19 Nov 2026 | 420 of 424 cases | Q1 met at Q4 design load |
| run6 | 19 Nov 2026 | 428 of 432 cases | first orchestrated run, failures at the 5 MB store write (D71) |
| run5 | 18 Nov 2026 | 463 of 468 cases | Spring Boot 4.1.2, 0 CRITICAL in own targets |
| run4 | 17 Nov 2026 | 379 of 386 scenarios | Trivy 17 CRITICAL |
| run1 | 27 Oct 2026 | 74 of 74 API and 22 of 22 UI scenarios | own suite |

This run (visteps1): 321 passed, 1 failed, 7 not run, of 329 scenarios. The counts are not directly comparable with the earlier runs: this run used the locked msds1 suite plus 3 scenarios (329 scenarios), while the earlier runs quote their own case counts (up to 552).

Points of comparison: Q1 is met this run per the suite's load report (19.93 of 20 reads/s, all operation p95 within target), where run13 missed once (list p95 347 ms) and run8 missed throughput; the pipeline load step itself failed here on a harness bug, which no earlier run reports. axe reports 0 violations again, as in run13, run12 and run11. The D169 multipart area was a build bug in run13 and is now decided behaviour with one disputed scenario (section 3.1). The earlier runs' bugs (D18, D52/D76, D90, D100, D101, D121, D158, D71) are not failing here. This run fixed the search overflow 500 and removed the 21 CRITICAL store image findings that earlier runs carried; 0 CRITICAL remains in everything the stack runs, where run4 still had 17.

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
- Machine, this run: 3.2 h of step time, agent cost 0.19 USD (plus Ollama Cloud tokens, billed by Ollama)
- Baseline without the factory: none in build.yaml (effort_baseline), so no ratio
- Note: nobody logged hours for this component; the people lines read 0 for that reason, not because nobody worked
