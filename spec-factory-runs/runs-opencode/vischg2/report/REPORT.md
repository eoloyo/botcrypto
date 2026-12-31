# Build report: Simpl-Open vocabulary-manager, run vischg2

## 1. In short

The factory built the vocabulary-manager component: a Spring Boot 4.1.2 backend on Java 21, a Vue 3 + Vite + TypeScript UI (PrimeVue unstyled, TailwindCSS), Apache Jena Fuseki 6.4.0 as the store (dataset `vocabulary`, E3), Keycloak 26.8.4 with the E1 realm, and an nginx proxy, all started by `bash stack.sh up`. The suite has 352 scenarios across 15 feature files. Final state: 351 passed, 0 failed, 1 not run, of 352. The one not-run scenario is kept `@wip` by decision D179. One fix round ran (step 55): 5 scenarios failed before it, all 5 were fixed, none was left, and no scenario that passed before the fix broke after it. Fuzzing found 0 server errors and 20 findings, all of them contract problems in the published OpenAPI or decisions the fuzz list does not credit, none a build bug. The independent Trivy scan found 0 CRITICAL and 40 HIGH, matching the build's own SECURITY-SCAN.md. The acceptance verdict as it stands is GOOD ENOUGH, with the observed runtime-errors check NOT MET. The load step failed on a test harness bug, so the 5 MB load profile is only partly measured.

## 2. Results

Overall, merging the three result files (`reports/api.json`, `reports/ui.json`, `reports/store-down.json`): **351 passed, 0 failed, 1 not run, of 352 scenarios.**

Note on the official count: `verification.md` (step 70a) reports 345 passed, 0 failed, 7 skipped of 352, because `verify.py` read only `api.json` and `ui.json` (`verification.json` lists exactly those two result files). The 6 store-down scenarios ran in the dedicated store-down run and all 6 passed; the 7th skipped scenario is the `@wip` one. I verified this by merging the reports scenario by scenario.

Per feature (passed, failed, not run, of total):

| Feature | Passed | Failed | Not run | Of |
|---|---|---|---|---|
| bp02b_extra.feature | 3 | 0 | 0 | 3 |
| change1.feature | 12 | 0 | 0 | 12 |
| change1_ui.feature | 4 | 0 | 0 | 4 |
| change2.feature | 7 | 0 | 0 | 7 |
| external_vocabularies.feature | 33 | 0 | 0 | 33 |
| limits.feature | 24 | 0 | 0 | 24 |
| security_health_routing.feature | 91 | 0 | 0 | 91 |
| status_access_external_ui.feature | 16 | 0 | 0 | 16 |
| store_down.feature | 6 | 0 | 0 | 6 |
| validation.feature | 33 | 0 | 0 | 33 |
| vocabulary_creation.feature | 13 | 0 | 0 | 13 |
| vocabulary_forms_ui.feature | 21 | 0 | 0 | 21 |
| vocabulary_list_ui.feature | 14 | 0 | 0 | 14 |
| vocabulary_queries.feature | 52 | 0 | 1 | 53 |
| vocabulary_versions.feature | 22 | 0 | 0 | 22 |

Per tag kind (a scenario counts once in each kind it carries; computed from the final reports, `COVERAGE.md` counts predate the change1/change2/bp02b features):

| Tag kind | Passed | Failed | Not run | Of |
|---|---|---|---|---|
| criterion (`AC_SIMPL-*`, story tags) | 133 | 0 | 1 | 134 |
| decision (D and E tags) | 351 | 0 | 1 | 352 |
| quality (Q tags) | 54 | 0 | 0 | 54 |
| rule (API-, BLG-, DDD-, MACH-, NFR-, OWA-, SEC-) | 229 | 0 | 0 | 229 |
| negative | 233 | 0 | 1 | 234 |
| a11y | 6 | 0 | 0 | 6 |
| store-down | 6 | 0 | 0 | 6 |
| wip | 0 | 0 | 1 | 1 |
| regression | 0 | 0 | 0 | 0 |
| UI scenarios (the four `_ui` features) | 55 | 0 | 0 | 55 |

Criteria: **84 passed, 0 failed, 1 not fully run, of 85 live criteria.** All 85 live criteria have a scenario (100%). The exception is `SIMPL-18162/AC4`, whose only scenario is the `@wip` one (D179). `verification.md` states the same: 85 of 85 with a scenario, 84 of 85 passing all.

Decisions: of the 224 decisions in the register, **171 passed, 0 failed, 1 not fully run, 52 with no scenario, of 224** (172 have a scenario when the store-down report is counted; `verification.md`, reading only the api and ui reports, says 166 with a scenario and 159 passing all). The only decision with a scenario that did not pass is D179. The 52 decisions without a scenario are build-inspection, documentation, deployment or platform items, each with a reason in `COVERAGE.md` (for example D2, D45, D61, D83, D85, D87, D93, E3, E6, Q3, D191).

Rules: 20 rules tested; every scenario carrying a rule tag passes in the combined results. (`verification.md` shows lower pass counts for BLG-err-problem, BLG-err-sanit, MACH-08 and NFR-07 only because it did not read the store-down report.)

The step 45 suite review is not present in this run: `RUN.json` records the tests as "taken over" from run msds1, and no `tests/review/SUITE-REVIEW.md` exists here or in the referenced runs. No step 45 flags or test writer answers are therefore recorded for this suite.

## 3. Failures

**Failing scenarios in the final run: none.** One scenario did not run: "An internal list error returns 500 with problem details" (vocabulary_queries.feature, tags `AC_SIMPL-18162_AC4`, D179, wip, negative). Cause: kept `@wip` by decision D179 because the build profile provides no 500 fault injection; `COVERAGE.md` records the unit tests and the D44 503 scenarios as the decided coverage. This is a decided coverage gap, not a build bug and not a test bug.

**Fix round (step 55, 30 Dec).** 5 scenarios failed before the fix, 5 were fixed, 0 were left. I compared the before-fix reports with the final reports scenario by scenario: no scenario that passed before the fix fails after it. `RUN.json` records `failed_before: 5`, `replaced_cited_after: 0`, `security_new_findings: 0`. All 5 were build bugs, now fixed:

1. "65 parts are refused also when only parts with an empty name pass the limit" (change2.feature, D215, D121). Tomcat drops a part with an empty name before `getParts()` reports it, so the build undercounted and accepted 65 sent parts. Fixed by counting boundary delimiters in the byte stream (`PartCountingValve`, `PartCounter`) while the container keeps reading names and values (D121), taking the higher of the container and raw count (D215).
2. "The part limit holds for a new version" (change2.feature, D215, D121). Same cause, same fix, through the shared `readMultipart` path.
3. "No version of a deprecated vocabulary can be made ACTIVE" (change2.feature, D216, D4). `patchVersionStatus` did not check the vocabulary status. Fixed: 409 with the decided detail before any write, plus a store-side guard.
4. "Deprecating a vocabulary and activating a version at the same time never leaves an ACTIVE version" (change2.feature, D216, D82). Race between deprecation and activation. Fixed: the conditional store update is guarded on the vocabulary status and the D214 cascade runs in the same transaction.
5. "More than 64 parts returns one body issue before unknown-field checks" (limits.feature, D52, D169, Q2, NFR-04, BLG-err-problem). Same D215 cause. A previous round had left this scenario as "not a build bug" citing D121; D215 removed that contradiction and this round settled it.

**Fuzz findings (fuzz-summary.md).** Schemathesis against the published contract `specs/api/vocabulary_openapi-tier1.yaml`, 30 examples per operation, seed 1: 20 operations, 24 failed checks, 4 explained by a decision, 20 findings, 0 server errors. None of the 20 findings is a build bug. The build serves `openapi-decided.yaml` (the published contract plus the decided changes) while the fuzzer fuzzes the published contract, so every decided deviation appears as a finding unless `fuzz-known.yaml` credits it. The build read the decisions it had; there is no reading gap on the build side. The causes, grouped:

- Integer range (7 findings): GET /content/{name}/versions/{version}, GET /external-vocabularies (pageSize), GET /vocabularies (page), GET /vocabularies/{name}/versions (pageSize), GET /vocabularies/{name}/versions/{version}, PATCH /vocabularies/{name}/versions/{version}, POST /vocabularies/searches (version inside items). Values such as 9223372036854775808 and 2624259748 are schema-valid because the published contract types page, pageSize and version as plain integer with no format and no maximum. The build rejects them per D22, D49, D91, D112, D116 (int32 range, pageSize at most 100), and the suite tests that boundary ("Maximum page size and int32 page number are accepted", "Invalid version path values get 400"). Cause: contract problem in the OpenAPI, plus decisions the fuzz list misses (D91 and D112 are not in `fuzz-known.yaml`; D22 and D49 are listed but were not credited for these cases).
- Unknown fields (2 findings): POST /external-vocabularies/content ("Unknown field") and PATCH /vocabularies/{name} ("Unknown field ''."). The request schemas do not declare `additionalProperties: false`, so the extra field is schema-valid; the build rejects unknown fields per D21, D52, D79. Cause: contract problem in the OpenAPI; the decisions are listed in `fuzz-known.yaml` but not credited here.
- Field length (1 finding): POST /vocabularies/{name}/versions with a description of about 66000 characters. The contract sets no maxLength on description; the build enforces 1 to 1000 per D37. Cause: contract problem; D37 is listed in `fuzz-known.yaml` but not credited.
- Check order, size before shape (3 findings): POST /vocabularies, POST /vocabularies/{name}/versions and one stateful case, all ST201 with 413 "The multipart request is larger than 6 MB" for a body that also breaks the schema. Cause: decision D51 with D15, D76, D169 (the size check runs before the shape check). One stateful case was credited to D51, the other two were not: a decision the fuzz list misses in matching.
- Exactly one search branch (1 finding): stateful POST /external-vocabulary/searches with both aliasUris and namespaceUris (an empty array). The contract has no oneOf; the build enforces exactly one branch per D68. Cause: contract problem plus a decision the fuzz list misses (D68 is not in `fuzz-known.yaml`; D38 covers only array sizes).
- Undocumented 401 (5 findings, stateful): the published contract documents no 401 response on any operation, while D17 and E1 decide 401 on every secured operation. D17 is listed in `fuzz-known.yaml` but the run did not credit it for these stateful cases. Cause: contract problem in the OpenAPI with the behaviour decided by D17.
- Undocumented 431 (1 finding, stateful): oversized headers get 431 per D158 and D178; the contract documents no 431 and `fuzz-known.yaml` lists neither decision. Cause: contract problem plus a decision the fuzz list misses.

No step 45 review file exists in this run, so no step 45 flag is recorded for any of these findings.

**Runtime errors (runtime-errors.md).** 108840 log lines read across the api, ui and fuzz windows; `runtime-errors.json` records no partly-read and no unread window, so the logs were read in full. 350 different error groups and 2 repeated warnings (acceptance.md counts 2664 log lines for them).

- About 347 groups during fuzz: Jena RIOT parser errors ("Out of place", "Failed to find a prefix name or keyword", "Broken IRI", "Undefined prefix", "Unterminated list" and similar). Caused by the fuzzer on purpose: it sends PNG, GIF, ZIP, RIFF and random bytes as `vocabularyFile`, and the build rejects them with 400 per D9 and D70. The parser logs each rejected upload at error level. Not a build bug. Observation: expected client errors are logged at error level, which inflates the error count; no test covers log levels.
- 3 groups during the api window (31 Dec, 11:55 to 11:56): "Undefined prefix:" twice and "Out of place: [KEYWORD:this]" once. Caused by tests on purpose: negative syntax scenarios that submit invalid Turtle, for example validation.feature "Syntax failure stops validation and leaves previous versions unchanged" and vocabulary_creation.feature "Incomplete vocabulary data is rejected and nothing is stored", whose request body contains the line "this is not Turtle", and the S7 and unregistered-namespace scenarios in validation.feature that use undeclared prefixes. The report anonymizes values and does not name the scenario per line, so this attribution is by content match, not confirmed per line.
- 1 proxy 5xx during the api window. Most likely caused on purpose by limits.feature "A fifth simultaneous large upload gets the decided 503" (D92, D119), the only api-window scenario that deliberately produces a 5xx through the proxy. The log line is anonymized, so this is attribution by elimination. If it is not that scenario, it is an unknown 5xx and a candidate build bug no test caught.
- Warning 1: riot "Unicode replacement character U+FFFD in prefixed name", 1018 times during fuzz. Caused by the fuzzer on purpose (invalid UTF-8 in uploaded content, rejected per D9 and D70).
- Warning 2: Keycloak "Client ... has fullScopeAllowed switch enabled. This client switch is deprecated", 422 times (284 during api, 138 during ui). Environment: Keycloak 26.8.4 logs this at every token issuance for the clients of the E1 realm import. Not a build bug and not caused by a test on purpose; the E1 realm import sets the deprecated switch.

## 4. Traceability

- Live criteria with a scenario: 85 of 85 (100%).
- Live criteria with a passing scenario: 84 of 85 (98.8%). The exception is `SIMPL-18162/AC4` (only the `@wip` D179 scenario, not run).
- Live criteria with code according to the build's `TRACEABILITY.md`: all of them. Section 2 maps every in-scope story and its criteria to backend code, UI code and tests, including `SIMPL-18162/AC4` (`error/GlobalExceptionHandler.java` per D179). Criteria with nothing: none. Caveat: `TRACEABILITY.md` numbers the Given/When/Then blocks of some stories as extra criteria (for example SIMPL-18161 AC3, SIMPL-18173 AC7) beyond the 85 live criteria of the verification; every one of the 85 live criteria does appear there with code.
- Decisions: 172 of 224 have a scenario when the store-down report is counted (166 of 224 in `verification.md`); 171 of 224 pass all their scenarios (159 of 224 in `verification.md`). The only decision with a scenario that did not pass is D179. The 52 decisions without a scenario are inspection, documentation, deployment or platform items, each with a reason in `COVERAGE.md`.

## 5. Quality of the build

Quality targets (Q decisions):

| Target | Target value | Measured value | Verdict |
|---|---|---|---|
| Q1 Performance | reads p95 at most 300 ms; create or new version p95 at most 3 s up to 1 MB and at most 30 s at 5 MB (D71); 20 reads/s and 1 write/s sustained | `load-throughput.json` (300 s, 20 users, D99 seed): all 14 operations met their p95 target, 0 errors, achieved 19.93 reads/s and 1.00 writes/s; GET /vocabularies p95 140 ms, POST /vocabularies/searches p95 51 ms, POST /vocabularies p95 57 ms. The large profile did not complete: `load-large.json` holds 1 request (POST versions 5 MB, p95 5756 ms, under the 30 s target) and 0 requests for POST /vocabularies 5 MB; `load.json` was never written. QUALITY.md self-reports create 1 MB p95 1.1 s and 5 MB 10.0 s | Met on the throughput profile; the 5 MB create profile is not fully measured (test bug, see section 6) |
| Q2 Limits | every decided limit enforced with its decided error | 44 scenarios tagged Q2 in `verification.md`, all pass; combined quality-tag count 54 passed, 0 failed, 0 not run of 54 | Met |
| Q3 Availability, backup, restore | backup, restore, RTO 30 min, RPO 24 h | Not measured in the suite; availability explicitly not measured under D191. QUALITY.md self-reports backup, restore round trip and compaction scripts tested manually | Not measured (D191); scripts self-reported tested |
| Q4 Design load | 1000 vocabularies with 20 versions, 20 concurrent users, 10 consuming services, two instances (D102) | Data side loaded and measured under Q1; 20 concurrent users represented by the 20 reads/s + 1 write/s mix; two instances verified live per QUALITY.md and BUILD-LOG (smoke.sh green, four parallel versions distinct). The 10 consuming services are not represented | Met in part |
| Q5 Coverage and scans | own coverage target; no HIGH or CRITICAL in own images and dependencies (D175 scopes: listed with reason does not fail) | Backend 408 tests, `mvn clean verify` green, JaCoCo 97.29% line and 92.77% branch against gates 80/60 (self-reported in FIX-ROUND.md and QUALITY.md; `report/coverage.md` did not check because no `quality.line_coverage_min` is set). UI 127 Vitest tests. Trivy: 0 CRITICAL, 40 HIGH across all targets | Coverage met against the build's own gates; scans met per D175 with 40 HIGH accepted with reasons and recorded as a deviation. 70c disputes one claim: "one store query per upload" is not accurate, `referenceCheck` sends up to two HTTP store calls (NFR-05) |
| Q6 Accessibility | WCAG 2.1 AA, keyboard operable | 6 axe scenarios pass with 0 violations (`reports/axe.json`: list, details, create form, update form, external list, external registration form); keyboard and cancel scenarios pass | Met. Caveat: `COVERAGE.md` records that D209 status dialogs do not reliably focus Cancel while QUALITY.md claims the focus lands on Cancel; no scenario asserts the focus target |

NFR-13: 70c judged it met (QUALITY.md gives Q1 to Q6 with measured values and states availability as not measured under D191).

Reuse (`REUSE.md`, 19 capability rows, 9 named patterns) with the 70c verdicts on the REUSE- rules: REUSE-01 met, REUSE-02 met (caveat: two small regex scans forced by D171 and D215 are recorded in BUILD-LOG but not in REUSE.md), REUSE-03 met, REUSE-04 met, REUSE-05 partly (no catalogue rows for http-client and participant-shared-code), REUSE-06 met, REUSE-07 partly (no rows for the D93 request validation choice, `PartCountingValve` or the prefix scanner), REUSE-09 met (the Silk jar removal is recorded as a deviation with proof).

Main 70c findings (design-review.md): (1) the physical data model is missing: D87 SHACL shapes and the LDM diagram are absent with no deviation note; DATA-03 and DATA-22 to DATA-25 not met. (2) No build test ties `OperationTable`, the constant limits and the nginx `trace_allow` map to `openapi-decided.yaml` (D93, D206); drift is caught only by live fuzzing. (3) `application.yaml` falls back to baked-in store passwords, against D83, E6 and SEC-X01 (MACH-07 partly). (4) No log record for 401, 403 or administrative writes (OWT-A09 partly; the DEVIATIONS row covers only alerting). (5) Store least privilege leaks: the Fuseki read user holds the `/data` graph store endpoint, so it can write (D83 not fully true); plus doc drift (docs/README.md says 370 tests and 98.1% against QUALITY.md 408 and 97.29%; BUILD-LOG says two replicas by default while compose.yaml runs one).

Disagreements (70c section 3): REUSE.md presents itself as complete (REUSE-07); the Q5 one-query claim; the OWT-A09 deviation row is too narrow; the "decisions not implemented as written" table is incomplete (D87, CODE-33, CODE-44 with D104, and the D83 `/data` gap are unrecorded); the secrets row is overclaimed; the BUILD-LOG two-replica claim contradicts compose.yaml; docs/README.md numbers are stale. 70c judged REUSE-07, the Q5 claim and the D83 least-privilege claim as not met where the build reports them met. The recorded deviations (CODE-11, CODE-21, CODE-52, SEC-11, OWT-A07, the D185 family, the store image jar) all match the code.

Own test coverage: backend 408 tests green with JaCoCo 97.29% line and 92.77% branch (self-reported; the orchestrator check did not run, no `quality.line_coverage_min` is set). UI 127 Vitest tests in 17 files. Mutation score: not measured.

Deviations from the rules (DEVIATIONS.md, with rule ids): API-46 (problem type URNs split belgif/simpl per D48); CODE-21, CODE-52, SEC-11 (JSON lines per D96, no LogWrapper or ELK, per D105); CODE-11 (no interfaces for single implementations, per D135); OWT-A07 part (no failed-token limiting, per D164); the D185 platform family (TLS in transit, encryption at rest, alerting deferred); D83 part (store users can start compaction, per D193); Q5 own images (40 HIGH remain with no reachable fix, per D175 with reasons); REUSE-09 and D175 (own store image with the unused Silk jar deleted, owner decision of 29 Dec 2026); D94 trace context part (own `TraceContextFilter` instead of Micrometer Tracing); D166 (`allowTrace=true` so the service answers TRACE itself); D158/D178 residual (requests beyond the raised proxy limits still get the server default answer). 70c found additional unrecorded gaps: D87 (DATA-03, DATA-22 to DATA-25), CODE-33, CODE-44 (D104), the D83 `/data` least-privilege gap, and an OWT-A09 gap wider than the recorded row.

Scan results (`scan-summary.md`, independent Trivy, 30 Dec 22:05) against what `SECURITY-SCAN.md` says it fixed or accepted:

| Target | CRITICAL | HIGH |
|---|---|---|
| deps | 0 | 0 |
| quay.io/keycloak/keycloak-26.8.4 | 0 | 1 |
| backend-1.0.0 | 0 | 2 |
| fuseki-1.0.0 | 0 | 19 |
| proxy-1.0.0 | 0 | 9 |
| ui-1.0.0 | 0 | 9 |

Total: 0 CRITICAL, 40 HIGH. SECURITY-SCAN.md says it fixed the one dependency CRITICAL (Tomcat CVE-2026-118028, overridden to 11.0.29) and removed the unused Silk jar that carried all 21 CRITICAL and 32 Java HIGH of the store base image (owner decision of 29 Dec 2026, recorded in DEVIATIONS.md). It accepts the remaining 40 HIGH with reasons (pinned base images carry no fix, the sandbox forbids `apk add` and `apt-get` inside Dockerfiles, the vulnerable code paths are not reachable) under D175, which counts listed-with-reason HIGH as not failing Q5. The independent counts match the build's claims exactly. Semgrep: 4 findings (1 ERROR, 3 WARNING), 0 new since the start of the cycle; gitleaks not run; Opengrep not run; Sonar not run (SonarQube did not come up within 420 s).

## 6. Technology stack, stability, acceptance, regressions

**Technology stack.** `report/stack.md` says: "No `technology_stack` in build.yaml or project.yaml: not checked." `check_stack.py` therefore had no stack to check against and no check ran. Per `acceptance.md` the stack check is observed, not blocking. The build profile in `RUN.json` names the stack (Java 21, Spring Boot 4.1.2, Maven; Fuseki dataset `vocabulary` per E3; Keycloak with the E1 realm; Vue 3 + Vite + TypeScript, PrimeVue unstyled, TailwindCSS per E6 and D167, served by nginx that proxies the API), and `REUSE.md` records the versions actually used (Spring Boot 4.1.2, Fuseki 6.4.0, Keycloak 26.8.4, vue 3.5.48, vite 6.4.6, primevue 4.5.5, tailwindcss 3.4.19), which match the profile. There is no mismatch to report, but also no formal check, because the project has no `technology_stack` entry (question R-011).

**Stability.** No unstable scenario. `verification.md` records 0 unstable scenarios, and my own comparison of the first and second run reports (`reports/api.json`, `reports/ui.json` against `reports/rerun/`) found no scenario whose result changed. The second run repeated 345 passed, 0 failed, 7 not run of 352 in the api and ui reports, identical to the first. There is no scenario to name.

**Acceptance.** The verdict of `acceptance.md` as it stands: **GOOD ENOUGH.** Its table:

| Check | Blocking | Result | Detail |
|---|---|---|---|
| regressions | yes | met | 0 of 0 regression scenarios passed |
| server_errors | yes | met | 0 server errors, 20 other fuzz findings |
| criteria | yes | met | 84 of 85 live criteria with a scenario pass all their scenarios (98.8%, minimum 90%); 0 live criteria have no scenario |
| stack | observed | not measured | technology stack: not checked (no technology_stack in project.yaml) |
| coverage | observed | not measured | own line coverage: not checked (no quality.line_coverage_min) |
| interfaces | observed | not measured | no WireMock mappings, no stub journal read, no neighbour contract in the input |
| size | observed | not measured | 6445 own lines, 85 criteria, 75.8 lines per criterion (no target, reported only) |
| runtime_errors | observed | NOT MET | 350 different errors (2664 log lines) and 2 repeated warnings in the service logs during api, ui, fuzz |
| unstable | observed | met | 0 unstable scenarios |
| security | observed | met | Semgrep 4 (ERROR 1, WARNING 3); gitleaks not run; Opengrep not run; 0 new since the start of the cycle |

`acceptance.md` has no "cannot verify" line. Its known-issues line is: "Observed checks not met: runtime_errors". In its Definition of Done table the first item is NOT MET (84 of 85 live criteria pass all their tests), "No known bug comes back", "Fuzzing causes no server error" and "No critical or high vulnerability left" are met, the static analysis, coverage and stack items are not checked or not measured, and the remaining items are "to confirm" by the architect or product owner.

Known issues, sorted:

Build bugs (none confirmed open in the final run; the candidates below come from the 70c review and `COVERAGE.md`, have no failing scenario, and are unconfirmed):
1. Baked-in store password defaults in `application.yaml` (70c finding 3; against D83, E6, SEC-X01, MACH-07). Severity: medium (security configuration). Right behaviour: startup fails when the store passwords are missing.
2. The Fuseki read user can write through the `/data` graph store endpoint (70c finding 5; against D83 least privilege). Severity: medium (security). Right behaviour: the read user holds query rights only.
3. No log record for 401, 403 and administrative writes (70c finding 4; OWT-A09). Severity: low to medium. Right behaviour: denied calls and admin writes produce a log record.
4. D209 status dialog focus: `COVERAGE.md` says the focus stays on the Close button, QUALITY.md says it lands on Cancel. Severity: low if confirmed. Right behaviour per D209: focus on Cancel. Unconfirmed: the two documents contradict each other and no scenario asserts the focus target.
5. D65 S4 locations without angle brackets and D72/D114 UI alerts without the problem detail (`COVERAGE.md` findings). Severity: low. Unconfirmed: no scenario asserts these details.
6. The Q5/NFR-05 claim "one store query per upload" is inaccurate: `referenceCheck` sends up to two HTTP store calls (70c). Severity: low (documentation claim; the behaviour is bounded).

Test bugs:
1. `load/locustfile.py` `LargeUser` calls `self.user.wait_time()` as a function while `wait_time` is an int: TypeError, the large load profile crashed after 1 request, `run.sh` exit 1, no `reports/load.json`, and the load step is marked failed in `RUN.json`. The throughput profile completed and met all targets.
2. The `fuzz-known.yaml` matching did not credit decisions it lists (D17 for the stateful 401s, D21/D52 for the unknown-field cases, D37 for the long description, D51 for two of the three 413 cases), so decided behaviour appears as findings.
3. `verify.py` read only `reports/api.json` and `reports/ui.json`, so the 6 passing store-down scenarios are counted as skipped (345 passed, 7 skipped of 352 instead of 351 passed, 1 not run of 352).
4. On 31 Dec a person corrected one outdated scenario for D216 in the sealed suite, approved by the owner (RUNLOG reseal note). Which scenario is not recorded in the run log.

Spec gaps: the published OpenAPI lags the decisions (integer formats and maxima, 401/403/431 responses, `additionalProperties: false`, the exactly-one search branch, description maxLength); the 414 and 431 thresholds are not fixed by any decision; the audience of `/v1/openapi.yaml` is not decided; the upload slot unit (per instance or per stack) and the default replica count are not settled (BUILD-LOG says two replicas by default, compose.yaml runs one); no `technology_stack` entry exists in project.yaml. Questions in section 7.

Environment: Keycloak fullScopeAllowed deprecation warnings from the E1 realm import on Keycloak 26.8.4; SonarQube did not come up (Sonar not run); gitleaks and Opengrep not run; 40 HIGH in pinned base images with no reachable fix inside the sandbox rules, accepted per D175 with reasons.

**Regressions.** The register is empty: 0 regressions (`verification.md`, `verification.json`). Regression scenarios: 0 passed, 0 failed, 0 not run, of 0. No REG id failed. No REG id exists without a scenario, because there are no REG ids. Candidate regressions (build bugs found in this run that are not yet in the register):

1. D215 part undercount (build bug, fixed in the fix round). Failing scenarios: "65 parts are refused also when only parts with an empty name pass the limit", "The part limit holds for a new version", "More than 64 parts returns one body issue before unknown-field checks". Right behaviour: every sent part counts towards the limit of 64, also a part with an empty name; more than 64 gives 400 with one issue in body named body before the unknown-field check.
2. D216 activation guard (build bug, fixed). Failing scenarios: "No version of a deprecated vocabulary can be made ACTIVE", "Deprecating a vocabulary and activating a version at the same time never leaves an ACTIVE version". Right behaviour: a version PATCH to ACTIVE in a DEPRECATED vocabulary gets 409 with the decided detail and changes nothing, also under a concurrent deprecation.
3. The unconfirmed candidates in the known-issues list above (build bug items 1 to 6), if the owners confirm them.

## 7. New spec gaps

Questions for the owners that steps 20 to 30 did not raise, from the build log, the deviations, the fuzz findings and the 70c review. They go back into step 30 as findings:

- R-001: What are the decided thresholds for 414 (request target too long) and 431 (headers too large)? No decision fixes a number; the build chose 8192 bytes (BUILD-LOG, DEVIATIONS).
- R-002: Should the published OpenAPI carry the decided constraints so fuzzing against it stops reporting decided behaviour as findings: int32 format and maxima on page, pageSize and version (D22, D49, D91, D112, D116), maxLength 1000 on description and changelog (D37), `additionalProperties: false` on the request schemas (D21, D52, D79), the exactly-one-branch constraint on external search (D68), and the 401, 403 and 431 responses (D17, D158, D178)? Or should `fuzz-known.yaml` remain the standing record of the lag?
- R-003: Who may read `/v1/openapi.yaml`? The build assumed it is public like `/v1/health`; no decision says (BUILD-LOG assumption).
- R-004: Is the upload slot limit of D92 per backend instance or per deployment, and how many replicas should the delivered stack run by default? D102 wants two, the D92 503 must be observable through the proxy, BUILD-LOG says two by default while compose.yaml runs one.
- R-005: Is the residual of D158/D178 acceptable: a single header over 2 MB at a proxy or a request head over 8 MB at the backend still gets the server default HTML answer instead of problem+json?
- R-006: For D215, which count governs in a pathological multipart body whose part headers contain a delimiter-like byte sequence, where the raw boundary count can differ from what the container parses? No decision fixes that case (DEVIATIONS assumption).
- R-007: D209: which element must hold focus when a status dialog opens, Cancel or the Close button? `COVERAGE.md` and QUALITY.md contradict each other and no scenario asserts it.
- R-008: D65 and D72/D114: must S4 issue locations carry angle brackets, and must UI alerts after a failed status change carry the problem detail? `COVERAGE.md` records both as missing; no scenario asserts them.
- R-009: D83: should the decision name the Fuseki graph store endpoints explicitly so the read user cannot write through `/data`, and must startup fail when the store passwords are missing (SEC-X01, E6)? 70c found both gaps.
- R-010: OWT-A09 with D185: should denied calls (401, 403) and administrative writes produce a log record, separate from the platform alerting question?
- R-011: D87: is the physical data model (SHACL shapes per named graph run by the build's own tests, and the LDM diagram) still required? It is missing without a deviation note (DATA-03, DATA-22 to DATA-25 not met per 70c). And should project.yaml gain a `technology_stack` entry so the stack check can run?
- R-012: D93 and D206: should a build test compare the served contract with the operation table, the constant limits and the proxy allow map, so drift is caught without live fuzzing?
- R-013: E1: should the realm import stop setting the deprecated fullScopeAllowed client switch that Keycloak 26.8.4 warns about at every token issuance?

## 8. Compared with earlier runs

`RUN.json` names run13 to run1 for comparison. This run (vischg2): 351 passed, 0 failed, 1 not run of 352 scenarios; 0 CRITICAL in every scan target; axe 0 violations; acceptance GOOD ENOUGH; one fix round with 5 failures, all fixed. run13 (21 Nov 2026): 551 of 552 cases, Q1 missed once (list p95 347 ms), axe 0 violations, 1 build bug (D76 multipart limit, now D169). run12: 466 of 470 cases, Q1 met (list p95 280 ms), 2 build bugs and 1 test bug. run11: 547 of 549 after the API rerun, 1 build bug (D18). run10: 527 of 530, 3 build bugs. run9: 476 of 479, 2 UI failures. run8: 463 of 465, 1 UI failure, Q1 throughput missed. run7: 420 of 424. run6: 428 of 432. run5: 463 of 468, 0 CRITICAL in own targets. run4: 379 of 386, Trivy 17 CRITICAL. run1: 74 of 74 API and 22 of 22 UI scenarios.

Caveat: the counts are not directly comparable, because this run's suite was taken over from msds1 plus the change scenarios (352 scenarios), not the run13 suite (552 cases). Trends that do compare: no CRITICAL findings since run5 (run4 had 17); axe clean in every recent run including this one; Q1 met on the throughput profile here where run13 missed it once; this run ends with no failing scenario, where run13 ended with one failure.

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
- Machine, this run: 2.3 h of step time, agent cost 0.30 USD (plus Ollama Cloud tokens, billed by Ollama)
- Baseline without the factory: none in build.yaml (effort_baseline), so no ratio
- Note: nobody logged hours for this component; the people lines read 0 for that reason, not because nobody worked
