# Build report: Simpl-Open vocabulary-manager, run msds1 (28 December 2026)

## 1. In short

The run built the whole vocabulary-manager stack from the published Simpl-Open specs: a Spring Boot 4.1.3 backend on Java 21, an Apache Jena Fuseki 6.4.0 store, Keycloak 26.8.4 with the E1 realm, and a Vue 3 UI served by nginx. The black-box suite has 326 scenarios in 11 features. The result is 318 passed, 1 failed, 7 not run, of 326. The verdict of `acceptance.md` is GOOD ENOUGH. All 85 live criteria have a scenario and code; 84 pass all their scenarios. The one failure is a multipart part-count scenario that the step 46c ruling calls a test bug, resting on one open question for the owners (R-223). The fix round repaired 9 fuzz server errors and the Q1 response-time miss and broke nothing. Fuzzing found 0 server errors and 8 findings, all contract or fuzz-list gaps, not build bugs. The load step failed on a bug in the test harness, so the combined `load.json` was never written, but the throughput profile met every Q1 target. Scans show 0 CRITICAL and 31 HIGH, each HIGH listed with a reason and accepted under D175. This build is the baseline of the cycle.

## 2. Results

Overall: **318 passed, 1 failed, 7 not run, of 326 scenarios** (`report/verification.md`). The verification merges `reports/api.json` (behave without `@ui`, `@wip`, `@store-down`) and `reports/ui.json` (behave with `@ui`); a scenario counts as passed when it passed in either run. I reproduced these counts exactly from the two result files.

Per feature:

| Feature (file) | Passed | Failed | Not run | Total |
|---|---|---|---|---|
| Register, search, download and remove external vocabularies (`external_vocabularies.feature`) | 33 | 0 | 0 | 33 |
| Enforce decided request and upload limits (`limits.feature`) | 23 | 1 | 0 | 24 |
| Secure every operation and preserve the HTTP contract (`security_health_routing.feature`) | 91 | 0 | 0 | 91 |
| Status changes, access control and external vocabularies in the UI (`status_access_external_ui.feature`) | 16 | 0 | 0 | 16 |
| Respond when the vocabulary store is unavailable (`store_down.feature`) | 0 | 0 | 6 | 6 |
| Validate vocabulary content and references during creation (`validation.feature`) | 33 | 0 | 0 | 33 |
| Create a vocabulary through the API (`vocabulary_creation.feature`) | 13 | 0 | 0 | 13 |
| Vocabulary creation, update and validation in the UI (`vocabulary_forms_ui.feature`) | 21 | 0 | 0 | 21 |
| Vocabulary list, details and downloads in the UI (`vocabulary_list_ui.feature`) | 14 | 0 | 0 | 14 |
| Query vocabulary metadata, history, content and search results (`vocabulary_queries.feature`) | 52 | 0 | 1 | 53 |
| Create and change vocabulary versions (`vocabulary_versions.feature`) | 22 | 0 | 0 | 22 |

The 6 not-run scenarios in `store_down.feature` all passed in the dedicated store-down run (step `store_down`, `reports/store-down.json`, 6 passed, 0 failed, 0 not run, of 6, both before-fix and final). `verification.md` does not count that file because its `result_files` list only `api.json` and `ui.json`. The official numbers above keep the verification count. The 1 not-run scenario in `vocabulary_queries.feature` is the `@wip` scenario for SIMPL-18162/AC4, skipped on purpose per D179.

Per tag kind (a scenario with several tags counts once in each kind):

| Tag kind | Passed | Failed | Not run | Total |
|---|---|---|---|---|
| `ui` (feature-level tag, the three UI features) | 51 | 0 | 0 | 51 |
| `negative` | 208 | 1 | 7 | 216 |
| `store-down` | 0 | 0 | 6 | 6 (all 6 passed in the dedicated store-down run) |
| `wip` | 0 | 0 | 1 | 1 |
| `a11y` | 6 | 0 | 0 | 6 |
| criterion tags (`AC_*`) | 125 | 0 | 1 | 126 |
| quality tags (`Q1` to `Q6`) | 53 | 1 | 0 | 54 |
| rule tags | 269 scenarios carry a rule tag (`COVERAGE.md`); 20 rules tested. The failed scenario carries `BLG-err-problem` and `NFR-04`; the not-run scenarios carry `BLG-err-problem` (5), `BLG-err-sanit` (2), `NFR-07` (2) and `MACH-08` (1) | | | |

API features versus UI features: 267 passed, 1 failed, 7 not run, of 275 in the API features; 51 passed, 0 failed, 0 not run, of 51 in the UI features.

Criteria: 85 live criteria, 0 retired by a decision, 0 out of scope. 85 have a scenario, 0 have none, of 85. 84 pass all their scenarios; 1 does not (SIMPL-18162/AC4, whose only scenario is `@wip` and was not run); 0 criteria have a failed scenario, of 85. The one failed scenario carries no criterion tag, so no criterion fails through it.

Decisions: 224 decisions. 167 have a scenario, 57 have none, of 224. 157 pass all their scenarios; 10 have a scenario but not all passing (D17, D44, D48, D52, Q2, D103, D134, D162, D169, D179); 57 have no scenario, of 224. Of the 10, only D52, Q2 and D169 include the one failed scenario; the other seven lose full-passing status only through not-run scenarios (the 6 store-down scenarios and the 1 `@wip` scenario). D44 would be fully passing if the dedicated store-down run were counted. The 57 decisions without a scenario are mostly process, platform and quality decisions verified by build documents and checks rather than HTTP scenarios (for example D95, D131, D135, D175, D185, D191, D193, D202, Q3, Q4, Q5, E3, E6).

Rules: 20 rules tested (`verification.md`). All pass except through the one failure (`BLG-err-problem` 188 passed, 1 failed, 5 not run, of 194; `NFR-04` 42 passed, 1 failed, 0 not run, of 43) and the not-run store-down scenarios (`BLG-err-sanit` 0 passed, 0 failed, 2 not run, of 2; `NFR-07` 1 passed, 0 failed, 2 not run, of 3; `MACH-08` 1 passed, 0 failed, 1 not run, of 2).

## 3. Failures

### Failing scenario

**'More than 64 parts returns one body issue before unknown-field checks'** (`limits.feature:124`, feature 'Enforce decided request and upload limits', tags D52, D169, Q2, NFR-04, negative, BLG-err-problem). Failed step: `And the response has one issue in "body" named "body"`. The observed response has one issue in body named `unknown`, detail "Form field 'unknown' is not supported." (type `urn:problem-type:belgif:input-validation:schemaViolation`).

Cause: the scenario puts more than 64 parts on the wire, but the extra parts are ones the servlet container ignores (empty name, missing name attribute, missing Content-Disposition, parts after the closing boundary), plus an undefined field `unknown`. Per D121 (provisional) the container ignores such parts and the request is judged without them, so the decision logic sees at most 64 parts. The D169 check (more than 64 parts gives one issue in body named body, before the unknown-field check) never triggers, and the D52 unknown-field check answers first. The build showed that requests with more than 64 container-visible parts (named fillers, repeated names, file parts, empty values, unicode names, 600 and 1001 parts) do get the D169 body issue.

Classification: the step 55 code writer called it not a build bug; the step 46c trust ruling called it `test_wrong` (the suite misreads the D121/D169 interaction). The suite was not changed, so the scenario still fails. This is not a reading gap: the build did read D121 and D169, both of which it had. Whether it is finally a test bug or a spec gap depends on one open question, R-223 in section 7: does "more than 64 parts" in D169 count wire-level parts or only the parts the container reports? If the owner answers wire-level, the failure becomes a build bug.

### Fix round (step 55, round 2)

Before the round (`tests/work/reports/before-fix/`): 318 passed, 1 failed, 7 not run, of 326. The engine gave the code writer three findings: the 1 failed scenario, 9 fuzz server errors, and Q1 not met (GET /vocabularies p95 370 ms and POST /vocabularies/searches p95 1400 ms against the 300 ms target).

Fixed by the round:

- The 9 server errors (fuzz checks ST101/ST102, 500 Internal Server Error on POST /external-vocabularies, POST /vocabularies, POST /vocabularies/{vocabularyName}/versions, GET /content/{vocabularyName}, GET /health, GET /external-vocabularies/{name}, GET /vocabularies/{vocabularyName}, GET /external-vocabularies/{name}/content, DELETE /external-vocabularies/{name}). Spring parsed any multipart content type eagerly, so malformed bodies threw `MultipartException` into the generic 500 handler. `ProblemAdvice` now answers 400 "The multipart request body is not valid." for `MultipartException`, and 400 instead of 413 when a container size refusal happens on a body whose declared length is inside the 6 MB limit (D51). All nine operations verified 4xx live; well-formed requests unchanged. The final fuzz run has 0 server errors.
- Q1: the list now pages through an index-ordered subquery (D188) and the search drives its join from the VALUES clause inside the graph pattern; the store got an explicit 2560 MB heap. Measured at the full D99 seed, 180 s at 80 reads/s (four times the offered rate) plus 1 write/s, 0 errors: list p95 34.6 to 58.3 ms, search p95 57.9 to 81.8 ms, write p95 232 ms. 60 captured responses diffed against the old queries with 0 differences.

Left by the round: the 1 failed scenario, for the reason given above (not a build bug per the code writer; `test_wrong` per the 46c ruling). Scenario failures fixed by the round: 0 of 1.

Did a fix break a scenario that passed before? No. I diffed the before-fix and final result files scenario by scenario: the sets are identical (318 passed, 1 failed, 7 not run, same scenarios in each state, no status changes). The Semgrep count also did not change (8 WARNING before and after, 0 new). Note: an earlier repair round inside the build (`BUILD-LOG.md`) had already fixed 12 of 13 suite failures as build bugs and left this same 64-parts scenario.

### Fuzz findings

Final fuzz run (`report/fuzz-summary.md`, Schemathesis against `specs/api/vocabulary_openapi-tier1.yaml`, 30 examples per operation, seed 1): 20 operations, 20 failed checks, 12 explained by a decision, 8 findings, 0 server errors.

1. **POST /external-vocabularies/content, ST202 (schema-valid request rejected), 400 "Field 'ÅÜ...' is not supported."** Cause: Schemathesis sent a schema-valid multipart body with an extra field whose name holds non-ASCII characters. The build rejects it per D52, which says any field the OpenAPI schema does not define returns 400 "also where the schema does not say additionalProperties: false". Classification: a decision the fuzz list misses (`fuzz-known.yaml` has no D52 entry for this operation). Not a build bug. The published contract not closing the field set is anticipated by D52's own wording; whether the contract should still close it is R-224.
2. **PATCH /vocabularies/{vocabularyName}, ST202, 400 "Field '' is not supported."** Cause: an empty-named field is schema-valid, but D52 and D169 require known, non-empty names, and D121 keeps container-ignored parts out of the judgment. Classification: a decision the fuzz list misses (D52/D169), same contract note as above (R-224). Not a build bug.
3. **Stateful tests, ST103 (undocumented status code), 401 "Authentication is required.", six times.** Cause: the published contract does not document a 401 response, while E1 and D17 require authentication on every operation and the build answers 401 without a token. Classification: a contract problem in the OpenAPI. Not a build bug. Owner question R-225.

Step 45 did not flag any of these eight findings. The closest suite-review finding, SR-19, was about D158/D178 size thresholds, and the test writer rejected it (see R-228). The 12 explained checks are recorded contract-versus-decision differences, not findings: D9 (valid Turtle required though the file is typed binary), D91 (32-bit integers), D37 (description length), D49 (positive version in path), D22 (paging bounds), D19 (relaxed name filter pattern), D38 (search array bounds).

### Runtime errors

`report/runtime-errors.md` and `runtime-errors.json`: 84891 log lines read across the api, ui and fuzz windows; 0 errors; 1 repeated warning. The JSON lists no window as partly read and none as unread, so the service logs were read in full.

- **Keycloak warning, 262 times during the api window:** "Client <value> in the realm <value> has <value> switch enabled. This client switch is deprecated and will ..." (logger `TokenEndpoint.full-scope-allowed`). Cause: the E1 realm import (`keycloak/realm-simpl.json`) does not set `fullScopeAllowed` to false on its clients, so Keycloak 26.8.4 emits the deprecation warning at every token issuance. I grepped the realm file for that key and found none; I did not read the whole file. Classification: caused by the test setup on purpose. Every API scenario authenticates through the shared step "I am authenticated as ...", so the warning appears once per token request. It is not a build bug of the component, and no test catches it because it is a warning and no scenario fails because of it. A candidate improvement is to set `fullScopeAllowed` false in the realm import.

## 4. Traceability

- Live criteria with a passing scenario: **84, of 85** (98.8%). The exception is SIMPL-18162/AC4.
- Live criteria with a scenario at all: **85, of 85** (100%).
- Live criteria with code according to the build's `TRACEABILITY.md`: **85, of 85** (100%). I checked every criterion id of `verification.json` against the AC tables of `TRACEABILITY.md`: all 85 appear with an implementation and own tests. The file also maps SIMPL-393/AC1, which sits outside the 85 live criteria.
- Criteria with nothing: **none**. SIMPL-18162/AC4 has code (`ProblemFactory`, `ProblemAdvice`, `ApiErrorController`) and unit tests, but its only suite scenario is `@wip`: D179 accepts that there is no 500 fault injection, and the unit tests plus the D44 503 scenarios are the decided coverage.

## 5. Quality of the build

### Quality targets (Q decisions)

| Target | Target value | Measured value | Verdict |
|---|---|---|---|
| Q1 response time and throughput | reads p95 at most 300 ms, writes p95 at most 3 s, at the D99 design load (20 reads/s plus 1 write/s, 1000 vocabularies with 20 versions each) | Step 70 throughput profile (`reports/load-throughput.json`): 300.3 s, 20 concurrent users, offered rate met, 0 errors, all 14 operations under target (GET /vocabularies p95 110 ms, POST /vocabularies/searches p95 85 ms, writes p95 120 to 140 ms). The combined `reports/load.json` was not written because the large profile crashed (known issue 2), so the 5 MB large profile has no step 70 measurement. Build's own full-seed run (`QUALITY.md`): 180 s at 80 reads/s plus 1 write/s, 0 errors, every read p95 under 82 ms, write p95 232 ms. The 5 MB budget is covered by the passing scenario "A vocabulary file exactly at 5 MB is accepted within the write budget" (`limits.feature`, tag Q1) and the build's Playwright 5 MB test (20.8 s against the 30 s budget of D71) | Met on the throughput evidence; the large profile not measured in step 70 (harness bug, not a build fault) |
| Q2 limits | every decided limit enforced with a defined problem response | 43 passed, 1 failed, 0 not run, of the 44 scenarios tagged Q2. The failure is the 64-parts scenario (section 3). The build's own tests cover each limit at the boundary and above it (`QUALITY.md` Q2 table) | Not fully met in the suite; met in the build's own tests; the one failure is classified as a test bug pending R-223 |
| Q3 availability and recovery | availability 99.5% in office hours; RTO 30 minutes; RPO 24 hours | Availability not measured (D191 accepts this for a factory build; `QUALITY.md` states "Availability: not measured; needs production monitoring"). Recovery measured: backup and restore round trip 9 s against the 30 minute RTO (`ops/test-backup-restore.sh`) | Availability not measured (the NFR-13 reason is recorded under D191); recovery met |
| Q4 design load and scaling | design load named (D99); two or more backends on one store | 0 passed, 0 failed, 0 not run, of 0 scenarios tagged Q4 (verification counts no Q4 scenario). The throughput load ran at the D99 seed with 20 concurrent users. The build verified two instances on one store with `smoke.sh` after `docker compose --scale backend=2` (`QUALITY.md` Q4) | Met by the load run and the build's scaling check; no suite scenario carries Q4 |
| Q5 maintainability | JaCoCo line at least 80%, branch at least 60% (the build's own gate; no `quality.line_coverage_min` exists in build.yaml or project.yaml, so the engine coverage check is "not checked") | Backend line 94.04% (3028 of 3220 lines), branch 84.45% (1325 of 1569 branches), JaCoCo report in `backend/target/site/jacoco`. UI lines 88.3% (778 of 881), branches 82.63% (628 of 760) per `ui/coverage/coverage-summary.json`. `trivy fs` on `work/`: 0 HIGH, 0 CRITICAL | Met against the build's own gates; the engine check is not configured. Mutation score: not measured anywhere in this run |
| Q6 accessibility | WCAG 2.1 AA | 0 axe violations on 6 pages (`reports/axe.json`); 6 passed, 0 failed, 0 not run, of the 6 scenarios tagged `a11y`; keyboard and focus behaviour tested in the build's 16 Playwright e2e tests, all passing | Met |

NFR-13 note: the 70c design review judged NFR-13 (quality targets documented with target, measured value and verdict) met. It also found one wrong figure in `QUALITY.md`: the store memory is stated as 2 GB while `compose.yaml` and `stack.sh` default to 4g.

### Reuse

`REUSE.md` records the reused product per capability (REUSE-05, REUSE-07) and the named patterns (REUSE-06): Keycloak 26.8.4, Nimbus JOSE+JWT 10.11, Spring Boot 4.1.3, Fuseki 6.4.0 on TDB2, Jena ARQ 6.3.0, n3.js 1.26.0, Resilience4j 2.3.0, Micrometer, Vue 3.5.48 with PrimeVue unstyled and TailwindCSS (E6, D167), nginx 1.31.11, and standard test tools. Every unused catalogue entry has a recorded reason (Spring Cloud Gateway, OpenBao, EJBCA, PostgreSQL, Kafka, MinIO, EDC, simpl-http-client, participant-fe-components, Neo4j, UVdesk). The 70c verdicts on the REUSE rules: REUSE-01, REUSE-04 and REUSE-07 (MUST) met; REUSE-02, REUSE-03, REUSE-05, REUSE-06 and REUSE-09 (SHOULD) met; REUSE-08 was not in the review set (it is a check-tool rule). 70c could not falsify any line of `REUSE.md`.

### Main 70c findings and disagreements

159 review rules checked: 116 met, 20 partly, 8 not met, 15 not applicable. Of the 58 MUST rules: 46 met, 5 partly, 2 not met (CODE-11 and OPS-37), 5 not applicable. The five most important findings: (1) CODE-11 (MUST) not met: service classes inject concrete collaborators; declared as deviation D135, provisional. (2) SEC-X01 (MUST) partly met: a blank store credential does not stop start-up, it fails per request. (3) `DEVIATIONS.md` is incomplete: it claims to list every rule not followed but misses CODE-33, CODE-44, CODE-45, ARCH-07, ARCH-19, ARCH-22, NFR-11, UX-01 and SEC-X01. (4) `QUALITY.md` contains a wrong figure (store memory 2 GB against the 4g default). (5) ARCH-07 and ARCH-19 partly met: the store and Keycloak run as single instances and availability is not measured. Disagreements with the build's own documents: 70c grades OWT-A09 and OWT-A04 less harshly than `DEVIATIONS.md` does (the component side is met; the missing legs are platform scope under D185); it found no verdict reversal (no rule the build calls met that 70c shows as not met, besides the `QUALITY.md` figure); and it found `REUSE.md` accurate.

### Own test coverage

Backend `mvn -o verify` green with JaCoCo line 94.04% and branch 84.45% against the 80%/60% gates; Spotless clean. `QUALITY.md` and `BUILD-LOG.md` count 92 backend tests; the fix round answer counts 95 including 3 new tests. The documents disagree on the count; the coverage percentages agree. UI: 96 Vitest tests pass, lines 88.3%, branches 82.63%, ESLint 0 errors, Prettier clean; 16 Playwright e2e tests pass; the SHACL test validates the four named graphs. Mutation score: not measured.

### Deviations from the rules (rule ids)

Recorded in `DEVIATIONS.md`: D48 against API-46; D105 against CODE-21, CODE-52 and SEC-11; D135 against CODE-11 (MUST, provisional); D164 against OWT-A07; D185 against OWT-A04, API-25, ARCH-17 and OWT-A09; D131 against OPS-11; D95 against OPS-33, OPS-35 and OPS-37; D95 with D175 against OWT-A03. Decisions not implemented exactly as written: D176 (no stored `vm:StatusChangeReceipt`; the conditional `vm:lastChangeId` token performs the check), D193 (Fuseki 6.4.0 instead of the named 6.2.0, because 6.2.0 carried 30 CRITICAL findings), the Q1 full D99 five minute duration (left to step 70 per D188), Q3 availability (not measured, D191), D179 (no 500 fault injection; the `@wip` scenario is the record). 70c adds that `DEVIATIONS.md` misses entries for CODE-33, CODE-44, CODE-45, ARCH-07, ARCH-19, ARCH-22, NFR-11, UX-01 and SEC-X01.

### Scan results

`report/scan-summary.md` (independent Trivy, 2026-12-28T16:01:56, HIGH and CRITICAL only):

| Target | CRITICAL | HIGH |
|---|---|---|
| deps | 0 | 0 |
| quay.io-keycloak-keycloak-26.8.4 | 0 | 1 |
| vm-factory-run14-msds1-backend-1.0.0 | 0 | 2 |
| vm-factory-run14-msds1-store-1.0.0 | 0 | 19 |
| vm-factory-run14-msds1-ui-1.0.0 | 0 | 9 |

Total: 0 CRITICAL, 31 HIGH. Set against the build's `SECURITY-SCAN.md`: the build fixed every CRITICAL it had found (Tomcat 11.0.27 CVE-2026-118028 in deps by upgrading to 11.0.29; 1 CRITICAL in the backend image; 30 CRITICAL and 80 HIGH in the store image by deriving it from Fuseki 6.4.0 without the Silk plugin; Keycloak upgraded from 26.8.3 to 26.8.4) and lists each of the 31 remaining HIGH with a reason (no patched base image tag exists and package installation inside a Dockerfile is prohibited in this environment; the Keycloak Java 21 package has no fixed version). D175 lets these stand when listed with a reason. The independent counts match the build's claims exactly. Semgrep: 8 WARNING, all the rule `request-host-used` in `nginx/nginx.conf.template` and `runtime/nginx.conf`, 0 new since the start of the cycle; gitleaks not run; Opengrep not run; SonarQube did not come up within 420 s, so Sonar was not run.

## 6. Technology stack, stability, acceptance, regressions

### Technology stack

`report/stack.md` (from `check_stack.py`) says: "No `technology_stack` in build.yaml or project.yaml: not checked." The check therefore had no project technology stack to compare against, and there are no matches or mismatches to report. The check is observed, not blocking (`acceptance.md`). For information only: the build profile in `RUN.json` names the stack, and `REUSE.md` shows what was built: Java 21 with Spring Boot 4.1.3 (the profile allows 4.1.2 or a newer 4.x patch), Fuseki 6.4.0 (decision D193 names 6.2.0; the difference is a recorded deviation in `DEVIATIONS.md` and `BUILD-LOG.md`, driven by the 30 CRITICAL findings of 6.2.0), Keycloak 26.8.4 with the E1 realm, Vue 3.5.48 with Vite, TypeScript, PrimeVue unstyled and TailwindCSS (E6, D167), served by nginx. No decision allows a stack mismatch because no check ran; the Fuseki version difference from D193 is the only visible difference from a named version, and it is recorded.

### Stability

`verification.md` reports **0 unstable scenarios** (a scenario whose result changed in the second run counts as failed). The rerun reports (`tests/work/reports/rerun/`) show the same outcome as the first run. There is no unstable scenario to name, so no test-versus-build cause assessment is needed.

### Acceptance

The verdict of `acceptance.md` as it stands: **GOOD ENOUGH**, made by the factory alone (no hand fix recorded). Its table:

| Check | Blocking | Result | Detail |
|---|---|---|---|
| regressions | yes | met | 0 of 0 regression scenarios passed |
| server_errors | yes | met | 0 server errors, 8 other fuzz findings |
| criteria | yes | met | 84 of 85 live criteria with a scenario pass all their scenarios (98.8%, minimum 90%); 0 live criteria have no scenario |
| stack | observed | not measured | technology stack: not checked (no technology_stack in project.yaml) |
| coverage | observed | not measured | own line coverage: not checked (no quality.line_coverage_min) |
| interfaces | observed | not measured | not checked: no WireMock mappings, no stub journal read (0 tried) and no neighbour contract in the input |
| size | observed | not measured | 9225 own lines, 85 criteria, 108.5 lines per criterion (no target: reported only) |
| runtime_errors | observed | met | 0 different errors (0 log lines) and 1 repeated warning in the service logs during api, ui, fuzz |
| unstable | observed | met | 0 unstable scenarios |
| security | observed | met | Semgrep 8 (WARNING 8); gitleaks not run; Opengrep not run; 0 new since the start of the cycle |

`acceptance.md` has no "cannot verify" line (`cannot_verify.decides` is false and its reasons list is empty), so there is nothing to repeat. Its Definition of Done table marks "Every acceptance criterion of the story is met" as **NOT MET** (84 of 85 live criteria pass all their tests) and leaves the people items (NFR confirmation, bug acceptance, documentation, story acceptance, commit and push) to confirm by the architect and the product owner. I repeat this without softening it: the run is GOOD ENOUGH by the factory bar, and the DoD criterion item is NOT MET.

### Known issues, sorted

1. **Test bug:** the failing scenario "More than 64 parts returns one body issue before unknown-field checks" (`limits.feature:124`). The 46c ruling calls it `test_wrong`; the suite expects a wire-level part count that D121 (provisional) and D169 do not define. No build bug severity applies while that ruling stands. If the owner answers R-223 as wire-level, it becomes a build bug of medium severity (the decided limit D169 not enforced on the wire).
2. **Test bug (harness):** the step 70 load step failed. `tests/work/load/locustfile.py` line 298 sets `LargeUser.wait_time = 1` as an integer while Locust calls `wait_time()` as a method (the base class defines it as a method at line 189), so the large profile crashed with "TypeError: 'int' object is not callable", `run_load.py` exited 1 and no `reports/load.json` was written. Step 45 flagged this file (SR-03, shape clock and seeding) and the test writer marked SR-03 fixed, but this defect remains. Effect: the 5 MB large profile has no step 70 measurement. Not a build bug.
3. **Spec gap (contract):** the 8 fuzz findings of section 3. Six are undocumented 401 responses in the published OpenAPI (R-225); two are field rejections that D52/D169 decide but the fuzz list does not explain (R-224). No build bug.
4. **Environment (reporting):** `verification.md` counts the 6 store-down scenarios as not run because `verify.py` read only `reports/api.json` and `reports/ui.json`. The dedicated store-down run passed all 6 (`reports/store-down.json`, before-fix and final). The official numbers in this report keep the verification count; the passing store-down run is noted wherever it matters.
5. **Environment:** 31 HIGH findings remain in base images (0 CRITICAL), each listed with a reason in `SECURITY-SCAN.md` and accepted under D175. No patched base image tag exists and package installation inside a Dockerfile is prohibited on this machine.

### Regressions

The register is empty: there is no `input/regressions/REGRESSIONS.md` (the suite review recorded this assumption), so there are no REG ids. Regression scenarios: **0 passed, 0 failed, 0 not run, of 0**. No REG id failed (no bug came back) and no REG id lacks a scenario.

Candidate regressions (build bugs found in this run, not yet in the empty register):

- **Multipart 500 mapping.** Fuzz checks ST101/ST102 got 500 Internal Server Error on 9 operations (POST /external-vocabularies, POST /vocabularies, POST /vocabularies/{vocabularyName}/versions, GET /content/{vocabularyName}, GET /health, GET /external-vocabularies/{name}, GET /vocabularies/{vocabularyName}, GET /external-vocabularies/{name}/content, DELETE /external-vocabularies/{name}) because malformed multipart bodies threw `MultipartException` into the generic 500 handler. Right behaviour: 400 with a problem body, never 5xx (D51 shape error). Fixed in fix round 2 and verified 4xx live; the final fuzz run has 0 server errors.
- **Q1 over-target response times.** GET /vocabularies p95 370 ms and POST /vocabularies/searches p95 1400 ms against the 300 ms target at the D99 seed. Right behaviour: p95 under 300 ms. Fixed by the index-friendly queries (D188) and verified at the full seed.

Both are fixed and have no failing scenario now; they are candidates for the register so a later run can catch a return.

## 7. New spec gaps

Numbered as findings for step 30. The existing series in `decisions.md` runs to R-222, so these continue at R-223.

- **R-223:** Does "more than 64 parts" in D169 count the parts on the wire or only the parts the servlet container reports? D121 (provisional, owner question "Confirm.") says the container ignores parts with an empty or missing name, that the request is judged without them, and forbids an own multipart parser. The failing scenario needs a wire-level count; the build can only count container-visible parts. Owner question: which count does D169 mean, and should D121 and D169 say so explicitly? (From the failing scenario `limits.feature:124`.)
- **R-224:** Should the published OpenAPI close the request field sets (`additionalProperties: false`, non-empty part names), or should `fuzz-known.yaml` simply record D52 and D169 for the operations where the build rejects schema-valid fields? D52 already says the rejection applies "also where the schema does not say additionalProperties: false", so the decisions are clear; the open point is the contract and the fuzz list. (From the 2 ST202 fuzz findings.)
- **R-225:** Should the published OpenAPI document 401 (and 403) responses on every secured operation? E1 and D17 require authentication on every operation and the build answers 401 without a token, but the contract fed to the fuzzer documents no 401. (From the 6 ST103 fuzz findings.)
- **R-226:** Which contract is authoritative for fuzzing and for consumers: the published `specs/api/vocabulary_openapi-tier1.yaml` or the generated `docs/openapi-decided.yaml`? D79 names a `fuzz-known.yaml` that is not part of the input, and 12 of the 20 fuzz checks fail only because the published contract differs from the decided behaviour (D9, D19, D22, D37, D38, D49, D91). (From `BUILD-LOG.md` assumption 5, the fuzz results, and 70c finding 4.)
- **R-227:** D193 names Fuseki 6.2.0, but that image carries 30 CRITICAL findings (21 from the unused Silk plugin) and the build had to derive its store image from Fuseki 6.4.0. Should D193 name 6.4.0 or later? (From `BUILD-LOG.md` assumption 2.)
- **R-228:** D158 and D178 require 414, 431 and a 400 for too many parameters but give no numeric thresholds. The suite uses configurable sizes (`LONG_URL_SIZE`, `LONG_HEADER_SIZE`) rather than decided values. What are the decided thresholds? (Raised in step 45 as SR-19 and question 4; the test writer kept the configurable values; steps 20 to 30 did not settle it.)
- **R-229:** D92 caps concurrent uploads per backend instance while Q4 allows two or more instances. Should the suite have a single-instance endpoint for the fifth-upload scenario, or should D92 be restated per deployment? (Raised in step 45 as SR-25 and question 3; the test writer rejected the fix; steps 20 to 30 did not settle it.)
- **R-230 to R-232:** step 45 also left three owner questions open that steps 20 to 30 did not raise: whether absent paging links (`prev`, `next`) must be omitted or may be null (question 1, SR-04; the suite now accepts both), whether the 409 duplicate-name detail uses the submitted or the stored spelling (question 2), and whether D10's "validationWarnings is always present" applies to POST /external-vocabularies 201 (question 5; D26 and D30 suggest absent).

## 8. Compared with earlier runs

`RUN.json` names the earlier runs. Their counts are quoted as recorded there; the split of the not-passing cases into failed and not run is not recorded, and the suite size changed between runs, so the pass counts are not directly comparable with this run's 326 scenarios.

| Run | Date | Result as recorded | Notes |
|---|---|---|---|
| msds1 (this run) | 28 Dec 2026 | 318 passed, 1 failed, 7 not run, of 326 scenarios | GOOD ENOUGH; 0 CRITICAL, 31 HIGH; Q1 met on the throughput profile; axe 0 violations on 6 pages; 2 build bugs found and fixed in the fix round; 1 scenario failure left, classified as a test bug pending R-223; load step failed on a harness bug |
| run13 | 21 Nov 2026 | 551 passed, 1 not passing, of 552 cases | Q1 missed once (list p95 347 ms); axe 0; 1 build bug (D76 multipart limit, now D169); same input as run12 (noise run) |
| run12 | 20 Nov 2026 | 466 passed, 4 not passing, of 470 cases | Q1 met (list p95 280 ms); axe 0; 2 build bugs (D158, D52/D76) and 1 test bug |
| run11 | 20 Nov 2026 | 547 passed, 2 not passing, of 549 cases | after the API rerun (harness tag defect); Q1 met; axe 0; 1 build bug (D18) |
| run10 | 20 Nov 2026 | 527 passed, 3 not passing, of 530 cases | after the API rerun; two backends; 3 build bugs (D121 drops one) |
| run9 | 19 Nov 2026 | 476 passed, 3 not passing, of 479 cases | Q1 met at the D99 load; 2 UI failures (D100, D101 now) |
| run8 | 19 Nov 2026 | 463 passed, 2 not passing, of 465 cases | 1 UI failure on the report role (D90 now); Q1 throughput missed (D99 now) |
| run7 | 19 Nov 2026 | 420 passed, 4 not passing, of 424 cases | Q1 met at Q4 design load |
| run6 | 19 Nov 2026 | 428 passed, 4 not passing, of 432 cases | first orchestrated run; failures at the 5 MB store write (D71 now) |
| run5 | 18 Nov 2026 | 463 passed, 5 not passing, of 468 cases | Spring Boot 4.1.2; 0 CRITICAL in own targets |
| run4 | 17 Nov 2026 | 379 passed, 7 not passing, of 386 scenarios | Trivy 17 CRITICAL |
| run1 | 27 Oct 2026 | 74 passed, 0 not passing, of 74 API scenarios and 22 passed, 0 not passing, of 22 UI scenarios | own suite |

What is comparable across runs: the scan trend (17 CRITICAL in run4, 0 CRITICAL now), axe (0 violations in every recent run including this one), and Q1 (met in most recent runs; missed once in run13 at list p95 347 ms; met in this run at list p95 110 ms on the step 70 throughput profile). This run's input includes the decisions that closed the run 12 and run 13 questions (R-175 to R-222). `acceptance.md` names this build the baseline of the cycle.

## AI use

Added by the engine (pipeline/run.py), not by an agent. Classification provisional, to confirm against the AI@EC risk-level guidance.

- EU AI Act tier of the system built: minimal
- Data level fed to AI: 1 (Publicly available (PA))
- Providers: mistral-api (external-corporate), ollama-cloud (external-corporate)
- Models used by the agent steps: mistral/mistral-5-flash, ollama-cloud/deepseek-v4.1-flash:1214, ollama-cloud/glm-5.3-flash
- Confirmed by: Barry Nauta, 9 Dec 2026
- Last human eye: this report and the build are AI output until a person has checked them (CNECT condition 6).

© European Union 2026. Some content was created using OpenCode (models mistral/mistral-5-flash, ollama-cloud/deepseek-v4.1-flash:1214, ollama-cloud/glm-5.3-flash).

## Effort

Added by the engine (pipeline/effort.py), not by an agent. People log their own hours (`./factory effort`); the machine's time and cost come from RUN.json.

- People, specifications (shared by every run of the component): 0 h in 0 entries
- People, this run: 0 h in 0 entries
- Machine, this run: 3.4 h of step time, agent cost 2.39 USD (plus Ollama Cloud tokens, billed by Ollama)
- Baseline without the factory: none in build.yaml (effort_baseline), so no ratio
- Note: nobody logged hours for this component; the people lines read 0 for that reason, not because nobody worked

## Can the suite be trusted?

Checks on the tests themselves (`suite_trust.py`). They never change the verdict.

### api: 268 scenarios against an application that answers everything wrong

Requests: API_URL 280, STORE_DOWN_API_URL 0, UI_URL 0. Passed anyway: 0. Passed on an empty 200 answer: 0.

### store-down: 6 scenarios against an application that answers everything wrong

Requests: API_URL 0, STORE_DOWN_API_URL 15, UI_URL 0. Passed anyway: 0. Passed on an empty 200 answer: 0.

### ui: 51 scenarios against an application that answers everything wrong

Requests: API_URL 34, STORE_DOWN_API_URL 0, UI_URL 34. Passed anyway: 0. Passed on an empty 200 answer: 0.

### Load test

2317 requests in a probe of 90 s before the test. Requests in the result of the test itself: not named.


**Not independent:** the reader of step 46 and write_tests may be the same model family (zhipu)

### Expected values against their source

275 scenarios read, 4 findings, 24 dropped because a quote was not literally there or the second look did not confirm it, 0 without an answer.

| Scenario | Judgement | Expects | Source says | Why |
|---|---|---|---|---|
| features/external_vocabularies.feature:4 Registration returns metadata and supports normalized content lookup and deletion | contradicts | And the response header "Content-Disposition" is "attachment; filename=\"External{run}.ttl\"" | D41: GET /external-vocabularies/{name}/content returns the stored Turtle bytes, text/turtle, filename '<Name>.ttl'. | The step keeps the literal backslashes before the quotes, so the expected header value differs character by character from the filename the sources specify; the aliasUris and createdBy claims are not supported by D73/D27. |
| features/validation.feature:77 S1 reports a literal object of an object property in N-Triples form | contradicts | And the issue named "vocabularyFile" has location "statement '<http://example.org/{run}/s> <http://example.org/{run}/p> \"literal\"'" | D65: S1 and S2: statement '<subject> <predicate> <object>' with full IRIs and the literal as written. | The literal must appear as written in the file, in plain double quotes per D140/D181, but the step text carries literal backslashes that the location will not contain. |
| features/vocabulary_queries.feature:250 Full version details include metadata and the exact vocabulary content | contradicts | And the response header "Content-Disposition" is "attachment; filename=\"Vocab{run}-v1.ttl\"" | D29: Downloads return the stored Turtle bytes as uploaded, media type text/turtle, Content-Disposition attachment filename '<Name>.ttl' (latest) or '<Name>-v<n>.ttl'. | The expected header value contains literal backslashes that the specified filename 'Vocab{run}-v1.ttl' does not have; the createdBy claim is not decided by D27, which requires the email claim of whoever actually sent the create request. |
| features/vocabulary_queries.feature:350 Latest means highest number even when that version is DEPRECATED | contradicts | And the response JSON field "status" is "ACTIVE" | D5: GET /vocabularies, GET /vocabularies/{vocabularyName}, GET /content/{vocabularyName} and the search item with latest=true use the latest version. | The scenario just patched version 2, the latest, to DEPRECATED, so GET /vocabularies/{name} returns version 2 with status DEPRECATED, not ACTIVE. |

### Failed scenarios judged again

1 scenarios read, 1 rulings, 0 dropped because a quote was not literally there or the second look did not confirm it, 0 without an answer.

| Scenario | Judgement | Expects | Source says | Why |
|---|---|---|---|---|
| features/limits.feature:124 More than 64 parts returns one body issue before unknown-field checks | test_wrong | the response has one issue in "body" named "body" | D52: Any form field or JSON property the OpenAPI schema does not define returns 400 InputValidationProblem with one issue per unknown name (in: body) | Per D121 the container ignores the empty-name parts and the request is judged without them, so fewer than 65 parts exist and the D169 >64 'body' issue never triggers; the undefined 'unknown' field correctly yields the D52 unknown-name issue, which the observed response showed. |

