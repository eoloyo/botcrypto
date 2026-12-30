# Final report: vocabulary-manager, run simpl-open-vocabulary-manager-vischg1

Sources: RUN.json, report/ (verification.md and verification.json of step 70a, acceptance.md, scan-summary.md, fuzz-summary.md and fuzz.json, runtime-errors.md and runtime/*.json, design-review.md of 70c, stack.md, coverage.md, security.md, size.md), tests/work/COVERAGE.md, tests/work/reports/ (api.json, ui.json, store-down.json, before-fix/, load-throughput.json, load-large.json, axe.json), build/feedback/FIX-ROUND.md, build/work/ (TRACEABILITY.md, DEVIATIONS.md, REUSE.md, QUALITY.md, BUILD-LOG.md, SECURITY-SCAN.md, fuzz-known.yaml) and input/decisions/decisions.json.

Limits of this reading: `tests/review/SUITE-REVIEW.md` does not exist in this run. RUN.json records the suite as taken over from run msds1, and the msds1 directory on this machine is empty, so I could not read the step 45 suite review or the test writer's answers. Where the brief asks whether step 45 flagged a scenario, I say so explicitly. For runtime errors I read the step 70 summary files, not the raw container logs; those files state the log windows were read completely (`partly: false`). Scenario counts below are computed from the behave JSON reports; verification.md counts only the api and ui windows, and I give both where they differ.

## 1. In short

The factory built the Simpl-Open vocabulary-manager: a Spring Boot 4.1.2 backend on Java 21 with Apache Jena Fuseki as the store (E3), Keycloak for identity (E1), and a Vue 3 + Vite + TypeScript UI with PrimeVue unstyled and TailwindCSS (E6, D167) behind an nginx proxy. This run carried change 1, the owner's four choices V2, V3, V7 and V8, decided as D211 to D214 (optional change log on create, deprecated references block, a new version reactivates a deprecated vocabulary, deprecating a vocabulary cascades to its versions), plus one fix round.

The run scored GOOD ENOUGH. Across all run windows: 343 passed, 1 failed, 1 not run, of 345 scenarios. verification.md, which counts the api and ui windows only, reports 337 passed, 1 failed, 7 not run, of 345; the difference is the 6 store-down scenarios, which ran in their own window and passed. The one failure is a limits edge case blocked on a conflict between decisions D121 and D169, not on a confirmed build bug. The fix round fixed 19 of the 20 failures it was given and broke nothing that passed before. Fuzzing caused 0 server errors; its 23 findings are all cases where the build follows a decision and the published OpenAPI lags. Scans show 0 CRITICAL everywhere and 40 HIGH, each with a recorded reason. The load step itself failed on a test harness bug, but the throughput profile that did run met every target over the full 300 seconds.

## 2. Results

Headline, all run windows (api, ui, store-down), computed from the behave reports: **343 passed, 1 failed, 1 not run, of 345**. verification.md (api and ui windows only, the basis of the acceptance checks): **337 passed, 1 failed, 7 not run, of 345**. The 7 not run there are the 6 store-down scenarios plus the 1 `@wip` scenario; the store-down 6 passed in their own window, so across all windows only 1 scenario was never run.

Per feature, all windows:

| Feature | Passed | Failed | Not run | Total |
|---|---|---|---|---|
| bp02b_extra.feature | 3 | 0 | 0 | 3 |
| change1.feature | 12 | 0 | 0 | 12 |
| change1_ui.feature | 4 | 0 | 0 | 4 |
| external_vocabularies.feature | 33 | 0 | 0 | 33 |
| limits.feature | 23 | 1 | 0 | 24 |
| security_health_routing.feature | 91 | 0 | 0 | 91 |
| status_access_external_ui.feature | 16 | 0 | 0 | 16 |
| store_down.feature | 6 | 0 | 0 | 6 |
| validation.feature | 33 | 0 | 0 | 33 |
| vocabulary_creation.feature | 13 | 0 | 0 | 13 |
| vocabulary_forms_ui.feature | 21 | 0 | 0 | 21 |
| vocabulary_list_ui.feature | 14 | 0 | 0 | 14 |
| vocabulary_queries.feature | 52 | 0 | 1 | 53 |
| vocabulary_versions.feature | 22 | 0 | 0 | 22 |
| **Total** | **343** | **1** | **1** | **345** |

Per tag kind, all windows (tag assignments; a scenario with several tags counts once in each kind):

| Tag kind | Passed | Failed | Not run | Total |
|---|---|---|---|---|
| criterion (`AC_*`, `SIMPL-*`) | 204 | 0 | 1 | 205 |
| decision (`D*`, `E*`) | 1080 | 2 | 1 | 1083 |
| quality (`Q*`) | 54 | 1 | 0 | 55 |
| rule (`API-*`, `BLG-*`, `NFR-*`, `SEC-*`, `DDD-*`, `MACH-*`, `OWA-*`) | 372 | 2 | 0 | 374 |
| negative | 228 | 1 | 1 | 230 |
| ui | 55 | 0 | 0 | 55 |
| a11y | 6 | 0 | 0 | 6 |
| store-down | 6 | 0 | 0 | 6 |
| wip | 0 | 0 | 1 | 1 |
| regression | 0 | 0 | 0 | 0 |

verification.json's own counts (api and ui windows only) are close but not identical: criteria 202 passed, 0 failed, 1 not run, of 203 assignments; decisions 1098 passed, 3 failed, 13 not run, of 1114; rules 362 passed, 2 failed, 10 not run, of 374. The not-run entries there are the store-down window scenarios.

Criteria: **84 passed, 0 failed, 1 not run, of 85 live criteria** have all their scenarios passing (98.8 percent, minimum 90 percent). **85 passed, 0 failed, 0 not run, of 85** live criteria have a scenario at all. The one criterion not passing is `SIMPL-18162/AC4`: its only scenario, "An internal list error returns 500 with problem details" (vocabulary_queries.feature:81), is `@wip` per D179 (no fault injection; the criterion is met by unit tests of `GlobalExceptionHandler` and the D44 503 scenarios).

Decisions: of 224 decisions, 166 have a scenario and 58 have none. Of the 166 with a scenario, verification counts 156 with all scenarios passing, 3 with the one failed scenario (D52, D169, Q2, all through the single limits failure), and 7 with scenarios not run in the api and ui windows (D17, D44, D48, D103, D134, D162, D179). All of those except D179's `@wip` scenario ran and passed in the store-down window (they carry `@store-down`), so across all windows only D179 has a decision scenario that never ran.

## 3. Failures

### 3.1 The one failing scenario

**limits.feature:124, "More than 64 parts returns one body issue before unknown-field checks"** (tags D52, D169, Q2, NFR-04, negative, BLG-err-problem). The scenario sends 5 named parts (name, description, changelog, an `unknown` field, the vocabularyFile) plus 60 empty-name parts, 65 parts in total, and expects 400 with one issue in `body` named `body`, before the unknown-field check. The build answered 400 with one issue named `unknown`.

Cause and classification: **spec gap, the decisions D121 and D169 conflict for this input.** D169 says more than 64 parts gives 400 with one issue in `body` named `body`, checked before the unknown-field check. D121 says a part with an empty name is ignored by the container, the request is judged without it, and no own multipart parser may be built. Judged without the 60 empty-name parts, the request has 5 parts, so the part-count check does not fire and the D52 unknown-field issue is the answer the build gave. The code writer took exactly this position in FIX-ROUND.md ("not a build bug ... what D121 prescribes") and left the scenario failing. The suite reads D169 as counting the parts sent. The build could not satisfy the raw-count reading without an own multipart parser, which D121 forbids, so this is not a reading gap: both inputs were read. The question for the owner is R-001 in section 7. If the owner rules that sent parts count, this becomes a build bug (severity medium: the request is still refused with 400, only the issue name and check order differ).

### 3.2 The fix round (step 55)

One fix round ran. Before it: **20 failed, 325 passed, 0 not run, of 345** (15 api, 5 ui; RUN.json `failed_before: 20`). After it and the rerun: **343 passed, 1 failed, 1 not run, of 345** across all windows. So the round **fixed 19 failures, left 1, and broke 0 scenarios that passed before** (compared scenario by scenario between tests/work/reports/before-fix/ and the final reports; RUN.json `replaced_cited_after: 0`).

The 19 fixed failures were all change-1 gaps (D211 to D214): the missing change log default (D211), deprecated references warned instead of blocking (D212, 8 scenarios across change1.feature, validation.feature and the UI features), the vocabulary status not cascading to versions (D213, D214, 8 scenarios), and the UI not showing the validation report or the reactivation warning. The code writer implemented each decision, added unit and UI tests, rebuilt, and verified live (52 API checks and 9 browser checks, `mvn clean verify` green, smoke.sh 15 of 15).

The 1 left is the limits.feature:124 scenario above, which the code writer judged not a build bug per D121. No fix broke a previously passing scenario.

### 3.3 Fuzz findings (fuzz-summary.md, fuzz.json)

Schemathesis against the published contract `specs/api/vocabulary_openapi-tier1.yaml`: 20 operations, 27 failed checks, 4 explained by a decision, **23 findings, 0 server errors**. None of the 23 is a build bug. In every case the build answers what a decision decides and the published contract, which D39 keeps unchanged and D87 says step 70 keeps fuzzing, lags behind. Grouped by cause:

1. **ST201, 413 "The multipart request is larger than 6 MB", on POST /external-vocabularies, POST /vocabularies, POST /vocabularies/{name}/versions (3 findings).** The fuzzer sends a request that is both over 6 MB and schema-violating. D51 and D169 decide size (413) before shape (400). Decision the fuzz list misses (D51, D15, D76, D169). One stateful instance of the same cause was explained with D51; these three were not.
2. **ST202, 400 "Unknown field ...", on POST /external-vocabularies/content and PATCH /vocabularies/{name} (2 findings).** The published schema does not set `additionalProperties: false`, so the extra field is schema-valid; D52 decides unknown fields give 400 anyway. Contract problem in the OpenAPI, decided by D52.
3. **ST103, undocumented 401, on POST /vocabularies, POST .../versions, GET /content/{name}, GET /content/{name}/versions/{version} and 4 stateful operations (8 findings).** The published contract lists no 401 response; D17 decides 401 without a token on every secured operation. Contract problem in the OpenAPI, decided by D17. The build's fuzz-known.yaml lists D17, but the step did not explain these.
4. **ST202, 400 on integer and length values the published contract allows (9 findings).** "The version must be ..." on POST /vocabularies/searches; "The field 'description' ..." on POST .../versions; path value 9223372036854775807 (int64 max) on the version paths of GET /content/.../versions/{version}, GET /vocabularies/.../versions/{version} and PATCH .../versions/{version}; page or pageSize values beyond int32 on GET /vocabularies, GET /external-vocabularies and GET .../versions; "The array 'namespaceUris' ..." in the stateful tests. The published contract types these as plain integer with no `format: int32`, no maximum and no field length limits. D91 and D203 decide int32 and the maximum on every integer, D49 decides path values, D22 paging bounds, D37 field lengths, D38 and D56 the search arrays. Contract problem in the published OpenAPI, decided by those decisions.
5. **ST103, undocumented 431 "The request headers are too large", stateful (1 finding).** D158 and D178 decide 431 for headers too large; the contract documents no 431. Contract problem, decided by D158/D178. The same input flagged as ST201 was explained via D51.

The 4 explained findings are D9 (invalid Turtle rejected, twice), D19 (relaxed name filter pattern) and D51 (size before shape). Process observation: the build's own fuzz-known.yaml already lists most of these decisions (D17, D37, D49, D91 via D203, D52, D38, D15/D76), yet the step explained only 4 of 27 failed checks, so decided deviations are reported as findings. Whether step 45 flagged any of these scenarios and the test writer kept them: **cannot say, SUITE-REVIEW.md is not present in this run** (see the sources note above). No fuzz finding needs a new spec question; D203 already records that fuzz runs against the published file.

### 3.4 Runtime errors (runtime-errors.md)

372 different errors over 2976 log lines during api, ui and fuzz, plus 2 repeated warnings. The acceptance check `runtime_errors` is observed and NOT MET. One line per cause class (the 372 rows are nearly all one class; the full list is in runtime-errors.md):

- **backend error, riot Turtle parse messages, 370 distinct messages, about 2970 lines, all during fuzz: caused by the fuzzing on purpose.** The fuzzer uploads binary garbage as `vocabularyFile` (the published contract types the file as binary); D9 decides a 400 with one located syntax error and the build gives it (fuzz findings 1 and 4 in fuzz.json confirm). The riot lines are the Jena parser logging each rejected upload. Same input class as the suite scenario "Invalid Turtle returns one located syntax error and stores nothing" (validation.feature:18). Not a build bug in behaviour. Note: the build logs these expected client parse failures at ERROR level, which no test checks.
- **backend error during api, 2 x "riot: Undefined prefix:" and 1 x "riot: Out of place: [KEYWORD:this]": caused by tests on purpose.** fixtures/invalid.ttl (`ex:Broken :`) produces the undefined-prefix errors in "Invalid Turtle returns one located syntax error and stores nothing" (validation.feature:18) and the external register scenario (external_vocabularies.feature:81); the inline content "this is not Turtle" (validation.feature:46, vocabulary_creation.feature:86, vocabulary_forms_ui.feature:68) produces the KEYWORD:this error. All these scenarios passed, so the errors are the decided rejections being logged.
- **proxy 5xx, 1 during api: unknown.** The report strips the message values, so the request cannot be identified from the summary, and I did not read the raw proxy log. No passing scenario in that window expects a 5xx. One candidate explanation, not confirmed: the recorded residual of D158/D178 (requests beyond the raised proxy limits get the server's default answer, DEVIATIONS.md). I do not call it harmless.
- **warning, keycloak, 415 times (277 api, 138 ui), "Client ... has fullScopeAllowed switch enabled. This client switch is deprecated": caused by the test setup on purpose.** Every scenario that requests a token uses the E1 clients (vocabulary-tests and variants), imported with that switch; Keycloak logs the deprecation on each token request. Not a build bug.
- **warning, backend, 1186 times during fuzz, "riot: Unicode replacement character U+FFFD in prefixed name": caused by the fuzzing on purpose** (invalid UTF-8 in uploaded content), same class as the riot errors above.

## 4. Traceability

Live criteria with a passing scenario: **84 passed, 0 failed, 1 not run, of 85** (98.8 percent). With a scenario at all: **85 passed, 0 failed, 0 not run, of 85** (100 percent). With code according to the build's TRACEABILITY.md: all 85 criteria have a row in section 2 naming backend code, UI code and tests; no criterion has nothing. The one criterion without a passing scenario, `SIMPL-18162/AC4`, has code (`error/GlobalExceptionHandler.java`) and unit tests, and its suite scenario is `@wip` per D179.

Criteria with nothing: none. Decisions with no scenario: 58 of 224 (D2, D45, D61, E3, Q3, Q4, Q5, E6, D80, D81, D83, D85, D87 to D89, D93 to D99, D102, D104 to D107, D117, D120, D124, D129, D131, D135, D136, D152, D156, D157, D167, D170, D173 to D176, D183, D185 to D191, D193, D194, D201, D202, D206 to D208). Most are document, platform or measurement decisions, mapped in TRACEABILITY.md to DEVIATIONS.md, QUALITY.md or scripts rather than to code. TRACEABILITY.md section 4 lists what is not implemented and why: stories SIMPL-28680, SIMPL-393 and SIMPL-395 out of scope per D1 and D61; D120, D185, D190, D135, D105, D164, D166, D80, D165, D173 and D187 only in part or not as written, each with a DEVIATIONS.md row; Q1 and Q4 measured in part; D89, D156, D176 and D193 delivered as scripts without unit tests.

## 5. Quality of the build

Quality targets (Q decisions), with measured values:

| Target | Target value | Measured | Verdict |
|---|---|---|---|
| Q1 Performance | reads p95 at most 300 ms; create or new version p95 at most 3 s up to 1 MB and 30 s at 5 MB (D71); throughput 20 reads/s + 1 write/s for 5 minutes at 95 percent achieved (D99) | This run's load step failed on a harness bug (below), but load-throughput.json completed: 300.3 s, 20 users, achieved 19.95 reads/s and 1.00 writes/s, all 14 operations under their p95 targets (list p95 190 ms). load-large.json: 5 MB create p95 5693 ms against 30 s, met; the 5 MB new-version operation got 0 requests, not measured. QUALITY.md (28 to 29 Dec sessions): create 1 MB p95 1.1 s, 5 MB 10.0 s, list p95 133 ms, throughput 20 of 20 reads/s over 3 minutes | Met on throughput (full 300 s this run) and on the 5 MB create; the 5 MB new-version p95 is missing this run. 70c flags that QUALITY.md reports 3 minutes where D99 decides 5 |
| Q2 Limits | every limit of D15, D22, D37, D38, D56, D71, D76 enforced with its decided error | 43 passed, 1 failed, 0 not run, of 44 Q2-tagged scenarios; the failure is limits.feature:124 (section 3.1) | Not fully met; blocked on the D121/D169 spec gap |
| Q3 Availability, backup, restore | RTO 30 min, RPO 24 h, 99.5 percent availability | No scenarios. QUALITY.md: backup, restore with triple-count check and compaction tested as a round trip (627 triples before and after). Availability not measured | Partly measured; availability not measured, which D191 accepts, but QUALITY.md omits the D191 sentence "Availability: not measured; needs production monitoring" (70c finding) |
| Q4 Design load | 1000 vocabularies with 20 versions, 20 concurrent users, 10 consuming services; two backend instances (D102) | No scenarios. QUALITY.md reports live verification of two instances and the design seed under Q1; not re-measured in this run's suite | Reported met by the build, not measured in this run |
| Q5 Coverage and scans | own tests cover positive, negative and corner cases; line coverage target; no HIGH or CRITICAL in own images and dependencies (D175 scopes this) | Backend 387 tests green, JaCoCo 97.69 percent line and 93.61 percent branch against gates 80/60; UI 127 Vitest tests green. Trivy: 0 CRITICAL, 40 HIGH (39 in own images, 1 in keycloak), each with a reason in SECURITY-SCAN.md. Semgrep 4 (ERROR 1, WARNING 3), 0 new | Met with the recorded shortfall: 39 HIGH in own images accepted under D175 with reasons, recorded in DEVIATIONS.md |
| Q6 Accessibility | WCAG 2.1 AA | 10 passed, 0 failed, 0 not run, of 10 Q6-tagged scenarios; axe-core 0 violations on 6 pages (axe.json) | Met |
| NFR-13 (targets measured) | every quality target measured or listed as not measured with the reason | Q1 to Q6 carry measurements, but the availability target is neither measured nor listed as not measured with the D191 reason in QUALITY.md | Partly (70c verdict) |

The load step failure itself: RUN.json records `load` status failed, "the load test wrote no reports/load.json (run.sh exit 1)", with `TypeError: 'int' object is not callable` at `self.user.wait_time()` in the locustfile's `LargeUser`. That is a test harness bug, not a build bug. The two profile files it did write are the evidence quoted above.

Reuse (REUSE.md and the 70c verdicts on `REUSE-`): REUSE.md exists with one row per capability and nine named patterns. REUSE-01 met (Nimbus, keycloak-js, JDK SHA-256), REUSE-02 partly (N-Triples rendering, prefix directive scanning, media type and traceparent parsing are hand written), REUSE-03 met, REUSE-04 met, REUSE-05 partly (the D93 verdict, which validation approach was chosen, is missing and no own test compares the validation code with openapi-decided.yaml), REUSE-06 met, REUSE-07 partly (REUSE.md omits the D93 verdict, rows for own infrastructure components over 100 lines (ApiSupport 352, VocabularyRepository 1051, RequestPipelineFilter 320, OperationTable 212) and the http-client row, and cites a `stop_grace_period` that compose.yaml does not have), REUSE-09 met (the store image jar removal is recorded as a deviation).

Main 70c findings: (1) the D87 model deliverables are incomplete, the logical model is a table with no diagram and the SHACL physical model was not delivered, and nine DATA rules fail on this; (2) SOA-05 not met, the served contract declares 503 only on `/health`; (3) SEC-X01, application.yaml:51-54 bakes fallback store credentials into the image, so a missing credential does not stop the bare image; (4) REUSE.md incomplete as above; (5) token failures and 403 denials are never logged, only counted (OWT-A09, OWASP-10, CODE-20 partly). Verdict totals: of 59 MUST rules, 40 met, 16 partly, 3 not applicable; of 102 SHOULD rules, 65 met, 15 partly, 10 not met, 11 not applicable. Disagreements with the build's documents: the false `stop_grace_period` sentence in REUSE.md; REUSE.md presenting itself as complete; QUALITY.md missing the D191 sentence; QUALITY.md Q1 reporting 3 minutes where D99 decides 5; DEVIATIONS.md bundling the D185 MUST rules in one row instead of naming each (OWT-A04, API-25, ARCH-17, OWT-A09); SEC-X01, SOA-05 and MACH-07 partly reported nowhere.

Own test coverage: the engine check was not run (report/coverage.md: no `quality.line_coverage_min` in build.yaml or project.yaml). The build's own numbers are JaCoCo 97.69 percent line and 93.61 percent branch (backend) and 127 Vitest tests (UI). Mutation score: not measured, no report mentions it. Size: 6223 own lines in 64 files, 8081 test lines in 51 files, 73.2 own lines per criterion, no target set (report/size.md).

Deviations from the rules, with rule ids (DEVIATIONS.md): API-46 (problem type URNs, decided by D48); CODE-21, CODE-52, SEC-11 (log format and shipping, D105); CODE-11 (interfaces for single implementations, D135); OWT-A07 in part (failed-token limiting, D164); the D185 platform MUST rules (TLS in transit, encryption at rest, alerting; 70c notes they are bundled in one row instead of named per rule); D83 in part (store users can compact, D193); Q5 (39 HIGH in own images, reasons in SECURITY-SCAN.md); REUSE-09 and D175 (own store image with the unused Silk jar removed, owner decision of 2026-12-29). Decisions not implemented as written: D94 (own TraceContextFilter instead of Micrometer Tracing), D166 (allowTrace=true so the service answers TRACE itself), D158/D178 (residual default HTML answers beyond the raised proxy and server limits).

Scan results (scan-summary.md, independent Trivy, HIGH and CRITICAL) against what SECURITY-SCAN.md says it fixed or accepted:

| Target | CRITICAL | HIGH | Build's SECURITY-SCAN.md |
|---|---|---|---|
| deps | 0 | 0 | fixed: Tomcat overridden to 11.0.29 (CVE-2026-118028 was the one CRITICAL) |
| quay.io/keycloak/keycloak-26.8.4 | 0 | 1 | accepted with reason (no fixed version, newest patch release per D175) |
| backend-1.0.0 | 0 | 2 | accepted with reason (Ubuntu base, no reachable fix, sandbox forbids apt-get) |
| fuseki-1.0.0 | 0 | 19 | accepted with reason (Alpine base of the pinned E3 image); the 21 CRITICAL of the base were removed by deleting the unused Silk jar under the owner decision of 2026-12-29 |
| proxy-1.0.0 | 0 | 9 | accepted with reason (busybox in the nginx Alpine base) |
| ui-1.0.0 | 0 | 9 | accepted with reason (same base) |

The independent counts match the build's claims exactly: 0 CRITICAL everywhere, 40 HIGH in total. Semgrep 4 findings (ERROR 1, WARNING 3), 0 new since the start of the cycle and unchanged across the fix round; gitleaks not run; Opengrep not run; Sonar not run (SonarQube did not come up within 420 s).

## 6. Technology stack, stability, acceptance, regressions

**Technology stack.** report/stack.md says: "No `technology_stack` in build.yaml or project.yaml: not checked." check_stack.py therefore ran no checks; there are no matches and no mismatches to report. acceptance.md lists the stack check as observed, not measured, and observed checks never decide, so nothing blocks on it. For information only: RUN.json's build profile names the stack (Java 21, Spring Boot 4.1.2, Maven; Fuseki dataset `vocabulary` per E3; Keycloak with the E1 realm; Vue 3 + Vite + TypeScript, PrimeVue unstyled, TailwindCSS per E6 and D167, served by nginx) and REUSE.md records the versions the build actually used (Spring Boot 4.1.2, Fuseki 6.4.0, Keycloak 26.8.4, vue 3.5.48, vite 6.4.6, primevue 4.5.5, tailwindcss 3.4.19), but no automated check compared them.

**Stability.** verification.md names **0 unstable scenarios**; the rerun step ran and no scenario changed result between runs. There is nothing to name, and none counts as failed.

**Acceptance.** The verdict of acceptance.md as it stands: **GOOD ENOUGH**, made by the factory alone (no hand fix recorded). acceptance.md has no "cannot verify" line, so there is nothing to repeat. Its table:

| Check | Blocking | Result | Detail |
|---|---|---|---|
| regressions | yes | met | 0 of 0 regression scenarios passed (register empty) |
| server_errors | yes | met | 0 server errors, 23 other fuzz findings |
| criteria | yes | met | 84 of 85 live criteria pass all their scenarios (98.8 percent, minimum 90 percent); 0 live criteria have no scenario |
| stack | observed | not measured | no technology_stack in project.yaml |
| coverage | observed | not measured | no quality.line_coverage_min |
| interfaces | observed | not measured | no WireMock mappings, no neighbour contract in the input |
| size | observed | not measured | 6223 own lines, 73.2 lines per criterion, no target |
| runtime_errors | observed | NOT MET | 372 different errors (2976 log lines) and 2 repeated warnings |
| unstable | observed | met | 0 unstable scenarios |
| security | observed | met | Semgrep 4 (ERROR 1, WARNING 3); gitleaks not run; Opengrep not run; 0 new |

Known issues, sorted:

1. **Spec gap.** limits.feature:124 "More than 64 parts returns one body issue before unknown-field checks" (D52, D169, Q2, NFR-04): D121 and D169 conflict on whether empty-name parts count toward the 64. Question R-001. Not a build bug as the decisions stand; if the owner rules that sent parts count, it becomes a build bug, severity medium (the request is still refused with 400; only the issue name and check order differ).
2. **Test bug (harness).** The load step failed with `TypeError: 'int' object is not callable` in tests/work/load/locustfile.py (`LargeUser.wait_time`) and wrote no reports/load.json; the 5 MB new-version p95 was not measured this run. Not a build bug, no severity. The throughput profile completed and met its targets.
3. **Environment / observed check not met.** runtime_errors: 372 different errors and 2 repeated warnings. All but one are explained in section 3.4 as caused by the fuzzing or by negative tests on purpose; one proxy 5xx during api is unknown.
4. **Build bugs at rule level (70c), no scenario fails for them.** SEC-X01, fallback store credentials baked into application.yaml: severity medium (the deployed stack is safe because compose requires the env vars, but the bare image answers with defaults instead of stopping, and the rule demands stopping). SOA-05, the served contract declares 503 only on `/health`: severity low (clients cannot learn that store-dependent operations can answer 503). MACH-07 partly, same baked defaults. OWT-A09 / OWASP-10 / CODE-20, 401 and 403 denials are never logged, only counted: severity low.
5. **Unknown.** COVERAGE.md records three findings that the final run does not confirm: D209 dialog focus stays on Close instead of Cancel (contradicted by the passing scenario "The status dialog is operable by keyboard", which asserts the Cancel button has focus), D72/D114 (the UI alert after a failed status change omits the problem detail), D65 (S4 locations omit the angle brackets). The D-tagged scenarios for D65, D72 and D114 passed, so these are either fixed or not asserted; worth an architect look.

**Regressions.** From the verification: **0 passed, 0 failed, 0 not run, of 0 regression scenarios**; the register is empty (verification.json: regressions 0, regressions_failed [], regressions_without_a_scenario []). No REG id failed, because there are none, and no REG id lacks a scenario. Candidate regressions from section 3: no confirmed build bug exists, so none is listed. One conditional candidate: if the owner answers R-001 against the build, limits.feature:124 becomes a build bug whose right behaviour per D169 is 400 with one issue in `body` named `body`, checked before the unknown-field check. One watch item: the unexplained proxy 5xx during api (section 3.4).

## 7. New spec gaps

Questions for the owners that steps 20 to 30 did not raise, numbered as findings for step 30:

- **R-001.** D121 versus D169: when a multipart create carries more than 64 parts in total but some parts have an empty name, which answer is decided, the D169 body issue for the part count or the D52 unknown-field issue? D121 says the container ignores empty-name parts, the request is judged without them, and no own multipart parser may be built, so the service cannot count ignored parts. The failing scenario limits.feature:124 needs this answer.
- **R-002.** What are the decided size thresholds for 414 (URL too long) and 431 (headers too large)? D158 and D178 fix the codes but no decision fixes a number; the build chose 8192 bytes and recorded it as an assumption (BUILD-LOG.md, DEVIATIONS.md), and the suite had to make the test sizes configurable (COVERAGE.md).
- **R-003.** Who may read `GET /v1/openapi.yaml`? The build made it public like `/v1/health`; no decision says who may read the contract document (BUILD-LOG.md assumptions).
- **R-004.** Does the D92 upload slot limit (at most 4 concurrent large uploads per instance) apply to POST /external-vocabularies and its content upload as well? The build applied it only to POST /vocabularies and POST .../versions, the literal reading of D92 (BUILD-LOG.md assumptions).
- **R-005.** Should the published OpenAPI carry the decided integer formats (int32 and maxima, D91/D203), the 401/403/413/431 responses (D17, D158/D178) and the field limits (D37), so that fuzzing the published contract stops flagging decided behaviour as findings? D39 keeps the published file unchanged and D87 keeps step 70 fuzzing it; the build's fuzz-known.yaml lists the deviations but the step explained only 4 of 27 failed checks.
- **R-006** (from the 70c design review, not from the build log): should D87 be split, either dropping the LDM diagram and the SHACL physical model from the deliverables or giving the writer a template? Nine DATA rules currently hinge on one sentence, and the deliverables were not met.

## 8. Compared with earlier runs

RUN.json names the earlier runs of this component. Quoted as the project records them (their own reports use the "N of M" style; I have not recomputed them): run13 (21 Nov 2026) 551 of 552 cases, Q1 missed once (list p95 347 ms), axe 0 violations, 1 build bug (D76 multipart limit, now D169); run12 466 of 470, Q1 met (list p95 280 ms), 2 build bugs (D158, D52/D76) and 1 test bug; run11 547 of 549 after an API rerun, 1 build bug (D18); run10 527 of 530, 3 build bugs; run9 476 of 479, 2 UI failures (D100, D101); run8 463 of 465, 1 UI failure (D90), Q1 throughput missed (D99); run7 420 of 424; run6 428 of 432, failures at the 5 MB store write (D71); run5 463 of 468, 0 CRITICAL in own targets; run4 379 of 386, Trivy 17 CRITICAL; run1 74 of 74 API and 22 of 22 UI scenarios.

This run: **343 passed, 1 failed, 1 not run, of 345** across all windows (337 passed, 1 failed, 7 not run, of 345 in the api and ui windows that verification counts). The suite sizes differ between runs (this suite was inherited from msds1 plus the change-1 files), so the raw counts are not directly comparable. The trend is clear though: failures are down to a single limits edge case, axe is again 0 violations, and scans are at 0 CRITICAL where run4 had 17. This run also carried change 1 (D211 to D214) and a fix round that fixed 19 of 20 failures without breaking any previously passing scenario. The one remaining failure sits in the same limits area as run13's D76 multipart bug (now D169), but it is blocked on the D121/D169 question rather than on a known build bug. This run's baseline is simpl-open-vocabulary-manager-visteps1, and the suite was taken over from msds1.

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
- Machine, this run: 2.3 h of step time, agent cost 0.25 USD (plus Ollama Cloud tokens, billed by Ollama)
- Baseline without the factory: none in build.yaml (effort_baseline), so no ratio
- Note: nobody logged hours for this component; the people lines read 0 for that reason, not because nobody worked
