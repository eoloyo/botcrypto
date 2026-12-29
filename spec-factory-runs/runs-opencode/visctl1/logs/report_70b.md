# Build report: Simpl-Open vocabulary-manager, run visctl1 (29 December 2026)

## 1. In short

The run built the Simpl-Open vocabulary-manager component: a Spring Boot 4.1.4 backend (Java 21), an Apache Jena Fuseki 6.4.0 store (dataset `vocabulary`, E3), Keycloak 26.8.4 as identity provider (realm and users of E1), a Vue 3 + Vite + TypeScript UI with PrimeVue unstyled and TailwindCSS (E6, D167), and an nginx proxy that serves the UI and the API on one origin. The suite is the locked suite taken over from the reference run msds1 plus 3 scenarios (329 scenarios, 85 live criteria, 224 decisions).

Score: 314 passed, 8 failed, 7 not run, of 329 scenarios in the official verification (which reads the api and ui result files only). The 6 store-down scenarios ran in their own step and all passed, so including that run the suite stands at 320 passed, 8 failed, 1 not run, of 329. The one scenario never run is the `@wip` scenario for SIMPL-18162/AC4 (D179). 80 passed all their scenarios, 4 have a failing scenario, 1 was not run, of 85 live criteria. The acceptance verdict is **NOT GOOD ENOUGH**: the blocking check `server_errors` is not met because fuzzing caused 14 server errors (500 answers) and 33 other findings.

What it means: the build is functionally strong (95% of scenarios pass, all 85 criteria have a scenario, own coverage 96.3% line) but it is not shippable as it stands. Fuzzing found unhandled 500 answers on malformed `Accept` headers and on four POST operations, the load test missed the Q1 list target (p95 360 ms against 300 ms at the design load) and then crashed on a harness bug, and six UI scenarios still fail after the fix round, two of them on real build bugs (keyboard access to the status dialog, a page-reset race in the list).

Context: RUN.json marks this run as a benchmark control run ("mistral-5-flash through Vibe, input not sorted (control)", tests from msds1 plus 3 scenarios). The suite seal did not change during the run.

## 2. Results

Official verification (step 70a, result files `api.json` + `ui.json`): **314 passed, 8 failed, 7 not run, of 329** (95%). The 7 not run are the 6 store-down scenarios plus the `@wip` scenario. The separate store-down step ran those 6 and all passed (`reports/store-down.json`), so merged over all three result files: **320 passed, 8 failed, 1 not run, of 329**. The rerun produced identical results; 0 unstable scenarios.

Per feature (merged over api, ui and store-down runs):

| Feature | Passed | Failed | Not run | Total |
|---|---|---|---|---|
| Create a vocabulary through the API | 13 | 0 | 0 | 13 |
| Create and change vocabulary versions | 22 | 0 | 0 | 22 |
| Enforce decided request and upload limits | 23 | 1 | 0 | 24 |
| Query vocabulary metadata, history, content and search results | 52 | 0 | 1 | 53 |
| Register, search, download and remove external vocabularies | 33 | 0 | 0 | 33 |
| Respond when the vocabulary store is unavailable | 6 | 0 | 0 | 6 |
| Secure every operation and preserve the HTTP contract | 90 | 1 | 0 | 91 |
| Status changes, access control and external vocabularies in the UI | 13 | 3 | 0 | 16 |
| Tests of the BP02B step files that the locked suite did not have | 3 | 0 | 0 | 3 |
| Validate vocabulary content and references during creation | 33 | 0 | 0 | 33 |
| Vocabulary creation, update and validation in the UI | 21 | 0 | 0 | 21 |
| Vocabulary list, details and downloads in the UI | 11 | 3 | 0 | 14 |

Per tag kind (merged; a scenario with several tags counts once per kind; computed by joining the result files with the feature tags, so the totals differ slightly from COVERAGE.md, which classifies a few tags differently, for example the E decisions and the plain story tags SIMPL-18177 and SIMPL-18183):

| Tag kind | Passed | Failed | Not run | Total |
|---|---|---|---|---|
| criterion (`AC_*`) | 125 | 2 | 1 | 128 |
| decision (`D*`, `E*`) | 320 | 8 | 1 | 329 |
| quality (`Q*`) | 51 | 3 | 0 | 54 |
| rule (API, BLG, DDD, MACH, NFR, OWA, SEC, a11y) | 261 | 8 | 0 | 269 |
| negative | 212 | 4 | 1 | 217 |
| ui | 45 | 6 | 0 | 51 |
| wip | 0 | 0 | 1 | 1 |
| store-down | 6 | 0 | 0 | 6 |
| regression | 0 | 0 | 0 | 0 |

Criteria: 85 live criteria, 0 retired by a decision, 0 out of scope. 85 have a scenario (100%). 80 passed all their scenarios, 4 have a failing scenario (SIMPL-18163/AC1, SIMPL-18167/AC1, SIMPL-18176/AC1, SIMPL-18176/AC2), 1 was not run (SIMPL-18162/AC4, `@wip` under D179), of 85.

Decisions: 224 in total. Merged over all runs: 167 have a scenario, of which 145 passed all their scenarios, 21 have a failing scenario (D16, D18, D19, D20, D22, D23, D34, D35, D52, D60, D72, D75, D115, D122, D158, D169, D177, D178, D209, Q2, Q6), 1 has only a not-run scenario (D179), and 57 have no scenario. The official verification (api + ui files only) reports 167 with a scenario and 139 all passing; the difference is the 6 store-down scenarios, which that count treats as not run.

Rules tested: 20. All scenarios passed for API-12, API-36, API-37, API-38, API-39, API-44, BLG-col-paging, BLG-hlth-res, BLG-req-valid, OWA-API3, SEC-05. Rules with failures: MACH-04 (45 passed, 6 failed, of 51), BLG-err-problem (187 passed, 2 failed, 5 not run, of 194), NFR-04 (42 passed, 1 failed, of 43), NFR-10 (6 passed, 1 failed, of 7), DDD-04 (3 passed, 1 failed, of 4), DDD-05 (3 passed, 1 failed, of 4). BLG-err-sanit (0 passed, 0 failed, 2 not run, of 2), MACH-08 (1 passed, 0 failed, 1 not run, of 2) and NFR-07 (1 passed, 0 failed, 2 not run, of 3) have only not-run scenarios besides their passes.

## 3. Failures

### 3.1 The fix round (step 55)

Before the fix round: 279 passed, 43 failed, 7 not run, of 329 (11 API failures + 32 UI failures). After it: 320 passed, 8 failed, 1 not run, of 329 (merged). The fix round fixed **35 of the 43 failures** and left **8** (2 API, 6 UI). **No scenario that passed before the fix fails after it** (diff of `reports/before-fix/` against the final reports: 0 such scenarios), so no fix broke a previously passing scenario. The code writer's answer in `FIX-ROUND.md` claims all 43 fixed except the 64-parts one; that claim overstates the result, since 7 more scenarios still fail (the 414 scenario and 6 UI scenarios). RUN.json also records `security_new_findings: 2` for the fix step. The main fixes that held: the Graph Store staging path for large uploads (D92 slot 503 now works), the Tomcat connector and nginx error-document fixes (D158), content negotiation and `Vary: Accept` (D151, API-39), long offset arithmetic (D91/D22), `items[i].field` issue names (D182), blank node labels in locations (D199), removal of the change log field (D32), the Apply filters button, `aria-invalid` (D101), direct Download/Remove row buttons (D210), and the /forbidden redirect loop.

The 8 remaining failures, with cause and sort:

1. **"More than 64 parts returns one body issue before unknown-field checks"** (limits.feature; D52, D169, Q2, NFR-04, negative, BLG-err-problem). The answer carries an issue named `unknown` (the unknown-field check) instead of one issue in `body` named `body`. Cause: the request contains parts with empty or absent names, which the servlet container itself drops. D121 says the container ignores such parts, that the request is judged without them, and that the build must not write its own multipart parser, so the build cannot count them; the code writer verified live that 66 named parts do give the decided body issue. Sort: **spec gap** (D121 conflicts with the suite's reading of D169; recorded in BUILD-LOG.md and TRACEABILITY.md). Owner question R-1. If the owner rules that dropped parts count, this becomes a build bug.

2. **"An excessively long URL gets 414 problem json"** (security_health_routing.feature; D122, D158, D178, negative, BLG-err-problem). Expected 414, got 401 `urn:problem-type:simpl:unauthorized`. Cause: the scenario sends no token and a URL of about 1 MB (`LONG_URL_SIZE` default 1000000). The build raised the proxy and container limits and answers 414 itself in `AuthFilter` for URLs over 8192 characters (DEVIATIONS.md), but the authentication check runs first. The build verified 414 live only on an authenticated 9000-character URL. Sort: **spec gap** (the order of the 414/431 rejection versus 401 is not decided: D51 and D63 put authentication first for other checks, D158 and D178 promise 414/431 without conditioning on authentication). Owner question R-2. If the owner rules 414 first, this is a build bug and a reading gap, because the build had D158/D178 and tested only the authenticated path. The fix round claimed this fixed; it is not.

3. **"Cancelling a status dialog sends no request -- @1.3"** (status_access_external_ui.feature; ui, MACH-04, D209, Q6, negative). The variant dismisses the dialog with a button named "Close"; no such button exists (`ConfirmDialog.vue` has Confirm and Cancel, an Escape handler, a focus trap and a backdrop click), so the step times out. The @1.1 (Cancel) and @1.2 (Escape) variants pass. D209 names the buttons Confirm and Cancel and says "Cancel, Escape and closing the dialog change nothing", without naming a close control or its accessible name. Sort: **spec gap**. Owner question R-3. The test writer's own COVERAGE.md already flagged that D209 dialogs do not reliably focus Cancel, and the scenario was kept. Note: no `tests/review/SUITE-REVIEW.md` exists in this run (the suite was taken over locked from msds1 per RUN.json), so step 45's flags and the test writer's answers are not in this run's files; COVERAGE.md is the only record.

4. **"A user with neither role receives the authorization message"** (ui, MACH-04, D16, D18, negative). Signing in as ga-norole lands on `/forbidden`, which shows the D18 text "You are not authorized to perform this action." as page content. The suite's sign-in step requires reaching the list first and then expects the message as an alert, so it fails on the landing page. D16 makes every secured operation (including the list) answer 403 for this user; no decision says where such a user lands after sign-in or how the message is presented. The build recorded its choice (a small forbidden screen) in BUILD-LOG.md. Sort: **spec gap**. Owner question R-4. The fix round removed the redirect loop but the scenario still fails on the undecided landing page.

5. **"The status dialog is operable by keyboard"** (ui, MACH-04, Q6, D209, NFR-10). The scenario opens the row Actions menu with Enter, presses ArrowDown five times, then Enter; the dialog never opens. Cause read from the code: `ActionsMenu.vue` has no arrow-key handling. Enter toggles the menu, ArrowDown does nothing, the second Enter closes it again. The menu items are plain buttons (reachable by Tab), but the ARIA menu pattern the test assumes is not implemented. Sort: **build bug**, severity medium (the decided keyboard reachability of the status dialog, D209/Q6/NFR-10, fails on the tested path). Candidate regression. Part of the cause is undecided (owner question R-5 on the menu's keyboard model). Before the fix round this scenario failed earlier (no Apply filters button), so the failure moved rather than disappeared.

6. **"Name, status and creation date filters update the list"** (ui, MACH-04, AC_SIMPL-18163_AC1, D19, D20, D23, D34, D72, D177). The scenario selects the status option labelled "All statuses"; the UI offers "All", listed in `ui/UI-NOTES.md` under the free texts of D177. D177 says texts no decision fixes are free and tests do not check their wording. The "Active" and "Deprecated" selections (decided labels, D6) pass. Sort: **test bug** (the suite checks the wording of a free text that D177 exempts). Fix in the suite, no build change.

7. **"The list uses server pages of twenty rows"** (ui, MACH-04, D22, D34, D115). All paging assertions pass (20 rows, "Page 1 of 2", "Page 2 of 2", button states), then the stability wait fails deterministically in both runs. Cause read from the code: `VocabularyList.vue` resets `page` to 1 and reloads in a 300 ms debounced watcher on the name filter; the reset lands after the user has turned to page 2, so the list jumps back to page 1 and the end-of-list state never holds. Sort: **build bug**, severity medium (the decided server paging D22/D34/D115 is broken by this race). Candidate regression. Assumption: the mechanism is inferred from the code and the deterministic failure; I did not reproduce it live.

8. **"A viewer opens newest-first history with deprecated versions"** (ui, MACH-04, AC_SIMPL-18167_AC1, AC_SIMPL-18176_AC1, AC_SIMPL-18176_AC2, D16, D35, D60, D72, D75, DDD-04, DDD-05). The scenario asserts the exact path `/vocabularies/History{run}`; the UI opens the same details screen with a `#versions` fragment (the scroll-into-view mechanism, a choice recorded in BUILD-LOG.md). The page content is correct (newest first, deprecated version 1 with the "Latest ACTIVE version: 2" link). D35 decides one screen opened by two actions; no decision fixes the URL fragment. Sort: **test bug** (over-strict path assertion on an undecided detail). Fix in the suite.

### 3.2 Fuzz findings (fuzz-summary.md, Schemathesis, 30 examples per operation, seed 1)

20 operations, 40 failed checks, 7 explained by a decision, 33 findings, of which 14 server errors.

Server errors (14), all **build bugs** and candidate regressions that no test caught:

- 10 x ST121 "Server error on Accept header": a malformed `Accept: ;` returns 500 on POST /external-vocabularies/content, POST /external-vocabulary/searches, POST /vocabularies/{vocabularyName}/versions, GET /content/{vocabularyName}, GET /health, GET /external-vocabularies/{name}, GET /vocabularies/{vocabularyName}, PATCH /vocabularies/{vocabularyName}, GET /external-vocabularies/{name}/content, DELETE /external-vocabularies/{name}. D63 decides 406 for an unacceptable Accept value; a malformed header must never produce a 5xx. Right behaviour: 406 (or 400) problem+json.
- 4 x ST101 "Server error": POST /vocabularies, POST /external-vocabularies, POST /vocabularies/searches, POST /vocabularies/{vocabularyName}/versions return 500 "Internal Server Error" on fuzz input. Cause not identified in the fuzz reports (`fuzz.json` keeps no request detail); the backend logged "ProblemHandler: Unexpected error" 107 times and 9 dispatcherServlet exceptions during fuzz (runtime-errors.md). Right behaviour: a decided 4xx, never 5xx. I read the runtime error summary tables, not every one of the 211 rows, so I cannot tie each ST101 to a specific request.

Other findings:

- 9 x ST103 "Undocumented status code" (401 "Authentication is required."): **contract problem in the OpenAPI**. The published contract documents no 401 response on those operations; the build answers 401 per D17, D197 and E1. Not a build bug. Owner question R-6.
- 13 x ST202 "Schema-valid request rejected" (400): **decisions the fuzz known-list misses**. The build enforces decision rules the OpenAPI schema does not express: D52 (unknown fields, including empty and non-ASCII names, on POST /external-vocabularies/content and PATCH /vocabularies/{vocabularyName}), D37/D49/D91/D112 (field and path value rules, answers "The version must be ..."), D38/D68/D137/D182/D205 (search body and array rules, stateful tests), D19/D20/D130 (filter values, answers "The value must be be ..."). The contract-versus-decision differences are recorded under D39, D79, D110 and D116. Not build bugs; `fuzz-known.yaml` should carry them. Cosmetic note: the detail "The value must be be" has a duplicated word; field messages are free text under D55.
- 7 checks explained by a decision (D9 x2, D51 x3, D37 x1, D19 x1): correctly explained, no action.

### 3.3 Runtime errors (runtime-errors.md)

89338 log lines read during api, ui and fuzz; 211 different errors (1902 log lines) and 2 repeated warnings. I read the summary tables in full; the 211 rows are dominated by Jena RIOT parser messages and I did not read each row individually.

- 207 of the 211 errors are RIOT parser rejections ("Failed to find a prefix name or keyword", "Unrecognized keyword for directive", and similar) plus the repeated warning "Unicode replacement character U+FFFD in prefixed name" (733 times), all during fuzz. Caused by the fuzz on purpose: Schemathesis sends invalid Turtle, and D9 decides a 400 syntax error, which the build gives. Not build bugs.
- proxy 5xx, 117 times (api 1, fuzz 116). The fuzz share matches the 14 server-error findings plus Schemathesis retries. The single 5xx during the api phase could not be tied to a scenario from the summaries; unknown, candidate build bug.
- backend "ProblemHandler: Unexpected error", 107 times, all during fuzz. Build bug class: unhandled exceptions on fuzz input; matches the 500 findings above. Candidate regression.
- backend "[dispatcherServlet] Servlet.service() ... threw exception", 9 times, all during fuzz. Same class as the previous line. Candidate regression.
- keycloak warning "Client ... has fullScopeAllowed switch enabled. This client switch is deprecated", 265 times, all during api. Caused by the test setup: the E1/E7 realm import enables that switch on the test clients and Keycloak logs the deprecation once per token request. All token scenarios passed, so the tokens work. Environment/config, not a build bug.

The observed check `runtime_errors` is NOT MET in acceptance.md (211 errors, 2 warnings); it never decides the verdict.

## 4. Traceability

- Live criteria with a passing scenario: 80 of 85 (94.1%).
- Live criteria with a scenario at all: 85 of 85 (100%).
- Live criteria with code according to the build's TRACEABILITY.md: 85 of 85. Every in-scope story row names code and own tests. The "Not implemented" list covers only the out-of-scope stories (SIMPL-28680, SIMPL-393, SIMPL-395 per D1/D61) and five decision-level deviations (D103, D83, D95, D169 part counting, D185 platform items).
- Criteria with nothing: none. The 5 criteria not fully passing are SIMPL-18162/AC4 (scenario `@wip`, not run, D179), SIMPL-18163/AC1, SIMPL-18167/AC1, SIMPL-18176/AC1 and SIMPL-18176/AC2 (failing scenarios in section 3.1, items 6, 8, 8, 8 and 8 respectively; SIMPL-18163/AC1 fails on item 6).

## 5. Quality of the build

Quality targets (Q decisions), with measured values from the load reports, QUALITY.md and the coverage reports:

| Target | Target value | Measured | Verdict |
|---|---|---|---|
| Q1 response time and throughput (D99, D136, D183, D188) | list p95 at most 300 ms; writes p95 at most 3 s up to 1 MB; 5 MB within the 30 s write budget (D71); 20 reads/s + 1 write/s with no errors | Throughput profile at the Q4 seed (1000 vocabularies x 20 versions), 20 users, 300 s, 6287 requests, 0 failures, achieved 19.94 read/s and 1.0 write/s. Every operation met its p95 target except GET /vocabularies: p95 360 ms against 300 ms. Large profile: one 5 MB create took 462 ms (budget 30 s), then the harness crashed (`wait_time = 1` called as a function in `locustfile.py`, TypeError); no `load.json` was written and the load step failed | NOT MET (list p95 miss at design load); the 5 MB profile was not measured (test harness bug, not a build bug) |
| Q2 limits | every limit enforced with a defined error and a test at and above it | 43 passed, 1 failed, 0 not run, of 44 Q2-tagged scenarios; the failure is the 64-parts spec gap (section 3.1 item 1). Build unit tests cover the boundaries (QUALITY.md) | partly met |
| Q3 availability and recovery | RTO 30 min, RPO 24 h, availability 99.5% | Backup/restore round trip tested by the build (523 triples, restore refused when the backup is emptier, `--force` round trip exact). Availability not measured (D191) | partly measured by design |
| Q4 design load and scaling | 1000 vocabularies, 20 versions, 20 concurrent users | The throughput profile ran at that seed with 20 users for the full 300 s, 0 errors, one backend instance (D81/D189) | met for the run shape, with the Q1 list p95 miss noted; the large profile did not complete |
| Q5 maintainability | own tests green, coverage gate (line 0.80, branch 0.60), no HIGH or CRITICAL in own images and dependencies | 632 backend tests green (`mvn verify` with the JaCoCo check), 27 UI unit tests, Playwright e2e and axe scripts. Final JaCoCo (post-fix, 11:45): 96.3% line, 93.9% branch, gate met. QUALITY.md still quotes the pre-fix 99.1%/97.5%. Trivy: 2 HIGH remain in the backend image (CVE-2026-150246, accepted with reason in SECURITY-SCAN.md and DEVIATIONS.md) | partly met (coverage gate met; the no-HIGH target missed by 2 HIGH, accepted) |
| Q6 accessibility | WCAG 2.1 AA, keyboard operable | axe: 0 violations on 6 screens (reports/axe.json). But 8 passed, 2 failed, 0 not run, of 10 Q6-tagged scenarios (keyboard dialog and cancel @1.3, section 3.1 items 5 and 3) | partly met |
| NFR-13 (every Q target has a target and a measured value) | measured values reported for every Q | QUALITY.md gives target and value for every Q, and the 70c review judged NFR-13 met on the document. But the pipeline load measurement failed (no `load.json`) and QUALITY.md's coverage numbers are stale after the fix round | met on paper, with the load-step caveat |

Mutation score: not measured. Own line coverage: report/coverage.md says not checked (no `quality.line_coverage_min` in build.yaml or project.yaml); the build's own JaCoCo gate is the only coverage measurement.

Reuse (REUSE.md and the 70c verdicts): the capability table (14 rows: Keycloak, nimbus-jose-jwt, Fuseki, Jena, Spring Boot 4.1.4, JDK HttpClient, Micrometer, Vue 3.5, Vite 6, PrimeVue 4.5.1, Tailwind 4.1.4, N3, nginx 1.31.11, RFC 9457 problem details, EUPL 1.2) is true against the code (REUSE-07 met). 70c verdicts: REUSE-01 met (with the note that the UI hand-writes the OIDC flow and JWT claim decoding in `ui/src/auth.ts` instead of a library), REUSE-02 met, REUSE-03 met, REUSE-04 met, REUSE-05 **partly** (OpenBao, `participant-common` libraries and Spring Cloud Gateway are not reused and no reason sits in REUSE.md; only the simpl-http-client reason is recorded in DEVIATIONS.md), REUSE-06 met, REUSE-09 met.

Main 70c findings (design-review.md): MUST rules 44 met, 7 partly, 4 not met, 3 not applicable; SHOULD rules 66 met, 13 partly, 15 not met, 8 not applicable. The five most important: (1) no TLS anywhere (OWT-A04, ARCH-17 not met) while the served contract advertises an https servers URL; (2) graceful shutdown claimed in QUALITY.md but not configured (no `server.shutdown: graceful`; MACH-09, NFR-07 partly); (3) security events counted but not logged, and the alert metrics named in THREATS.md (`vm.auth.failures` and others) do not exist in `OperationMetrics` (OWT-A09 partly); (4) reuse gaps not recorded (REUSE-05) plus the hand-rolled UI OIDC client and store password defaults in code (`AppProperties.java`); (5) the D87 SHACL shapes and LDM diagram do not exist and are absent from DEVIATIONS.md (DATA-03 partly). Disagreements with the build's own documents: the graceful shutdown claim, the missing alert metrics, the missing local 401/403 logging (DEVIATIONS.md records only centralised audit logging as deferred), the missing D87 deliverables, and REUSE.md's completeness claim. The reviewer agrees with the build's honest rows on D83, D84, Q5's 2 HIGH and the D135 note.

Deviations from the rules (DEVIATIONS.md, with rule and decision ids): D103 (own `CircuitBreaker` instead of Resilience4j), D83 (shiro cannot express a read-only store user), D84 (`/v1/openapi.yaml` served without a token), D171 (regex prefix scan), D95 with D187 (no Spotless, ESLint, Prettier or per-view component tests; also OPS-37, CODE-54, CODE-55, SEC-02 partly), D135 with D187 (`StoreClient` concrete), D185 platform items (OWT-A04, API-25, ARCH-17, OWT-A07, OWT-A09), REUSE-05 (JDK HttpClient instead of simpl-http-client), and the Q5 miss (2 HIGH in the backend image). 70c additionally found items not recorded in DEVIATIONS.md: the graceful shutdown claim (MACH-09), the missing alert metrics and 401/403 logging (OWT-A09), the D87 deliverables (DATA-03), REUSE.md completeness (REUSE-05), secret defaults in code, the log format (CODE-21, CODE-50, CODE-52), ARCH-22, ARCH-27, ARCH-28, SEC-11, SEC-12, SEC-13, API-02, API-35, API-50, API-54.

Scan results (scan-summary.md, independent Trivy at 11:59, HIGH and CRITICAL only) set against the build's SECURITY-SCAN.md:

| Target | CRITICAL | HIGH | Build's SECURITY-SCAN.md says |
|---|---|---|---|
| d6fa62cdbf02 | 0 | 1 | not mentioned; the build claims 0 HIGH on the filesystem scan after the Vue upgrade |
| deps | 0 | 0 | 0 HIGH, 0 CRITICAL after upgrading Vue 3.5.13 to 3.5.42 |
| quay.io-keycloak-keycloak | 0 | 1 | 1 HIGH (CVE-2026-91403, vendor will_not_fix), accepted with reason |
| vm-factory-run14-visctl1-backend-1.0.0 | 0 | 2 | 2 HIGH (CVE-2026-150246, Ubuntu login/passwd), accepted with reason; was 19 HIGH before the base image switch |
| vm-factory-run14-visctl1-fuseki-1.0.0 | 0 | 19 | 19 HIGH (base image OS packages), accepted with reasons; the 21 CRITICAL and 32 HIGH of the removed silk-arq jar are gone |
| vm-factory-run14-visctl1-proxy-1.0.0 | 0 | 9 | 9 HIGH (3 busybox CVEs), accepted with reasons |

Two digest-named targets (`d1cc3eeca84b`, `4e89d2454f49`) were not scanned (Trivy pull failed with UNAUTHORIZED; the run went on). Discrepancy to resolve: the independent scan shows 1 HIGH on target `d6fa62cdbf02`, which scan-summary.md does not identify, while the build claims 0 HIGH on its filesystem scan; RUN.json records `security_new_findings: 2` for the fix step. Semgrep: 5 findings (ERROR 1, WARNING 4), 0 new since the start of the cycle; gitleaks and Opengrep not run. Sonar quality gate OK: 24 bugs, 7 vulnerabilities, 0 security hotspots, 5 code smells, 1.0% duplicated lines.

## 6. Technology stack, stability, acceptance, regressions

**Technology stack.** report/stack.md says: "No `technology_stack` in build.yaml or project.yaml: not checked." The check did not run, so there are no matches or mismatches to report. In acceptance.md the stack check is observed, not blocking. For the record, the build profile names Java 21, Spring Boot 4 (4.1.2 or a newer 4.x patch), Fuseki dataset `vocabulary` (E3), Keycloak per E1, Vue 3 + Vite + TypeScript + PrimeVue unstyled + TailwindCSS (E6, D167) and nginx; the build documents Spring Boot 4.1.4, Vue 3.5.13, PrimeVue 4.5.1, Tailwind 4.1.4, Fuseki 6.4.0, Keycloak 26.8.4 and nginx 1.31.11, all within that profile as far as the documents show, but no automated check verified it.

**Stability.** verification.md names 0 unstable scenarios (result changed in the second run; counts as failed). The rerun reports (`reports/rerun/api.json`, `reports/rerun/ui.json`) are identical to the first post-fix run, including the same 8 failures. There is no unstable scenario to name.

**Acceptance.** The verdict of acceptance.md as it stands: **NOT GOOD ENOUGH**, made by the factory alone (no hand fix recorded). There is no "cannot verify" line (acceptance.json has `cannot_verify.reasons` empty). Its table:

| Check | Blocking | Result | Detail |
|---|---|---|---|
| regressions | yes | met | 0 of 0 regression scenarios passed |
| server_errors | yes | NOT MET | 14 server errors, 33 other fuzz findings |
| criteria | yes | met | 80 of 85 live criteria with a scenario pass all their scenarios (94.1%, minimum 90%); 0 live criteria have no scenario |
| stack | observed | not measured | no technology_stack in project.yaml |
| coverage | observed | not measured | no quality.line_coverage_min |
| interfaces | observed | not measured | no WireMock mappings, no stub journal, no neighbour contract |
| size | observed | not measured | 5897 own lines, 85 criteria, 69.4 lines per criterion, no target |
| runtime_errors | observed | NOT MET | 211 different errors (1902 log lines) and 2 repeated warnings |
| unstable | observed | met | 0 unstable scenarios |
| security | observed | met | Semgrep 5 (ERROR 1, WARNING 4); gitleaks not run; Opengrep not run; 0 new |

Known issues, sorted (severity given for build bugs):

- Build bug, severity high: malformed `Accept: ;` returns 500 on ten operations (fuzz ST121; right behaviour 406 per D63). Blocks the acceptance bar.
- Build bug, severity high: 500 "Internal Server Error" on four POST operations under fuzz (ST101; cause not identified; right behaviour a decided 4xx). Blocks the acceptance bar.
- Build bug, severity medium: row Actions menu has no arrow-key support, so the status dialog is not keyboard operable on the tested path (scenario "The status dialog is operable by keyboard"; D209, Q6, NFR-10).
- Build bug, severity medium: the 300 ms name-filter debounce resets the list to page 1 after the user has paged (scenario "The list uses server pages of twenty rows"; D22, D34, D115).
- Spec gap: D121 versus D169 part counting (scenario "More than 64 parts...", owner question R-1).
- Spec gap: order of 414/431 versus 401 (scenario "An excessively long URL gets 414 problem json", owner question R-2; becomes a build bug if the owner rules 414 first).
- Spec gap: D209 close controls and focus (scenario "Cancelling a status dialog sends no request -- @1.3", owner question R-3).
- Spec gap: landing page and message presentation for a user with neither role (scenario "A user with neither role receives the authorization message", owner question R-4).
- Test bug: the suite checks the free text "All statuses" that D177 exempts (scenario "Name, status and creation date filters update the list").
- Test bug: the suite asserts an exact URL while the UI adds an undecided `#versions` fragment (scenario "A viewer opens newest-first history with deprecated versions").
- Test bug (suite harness, not the build): the load locustfile crashes on `wait_time` (int called as a function), so the large profile and `load.json` are missing and Q1's 5 MB case was not measured.
- Environment: the keycloak fullScopeAllowed deprecation warning (265 times during api) comes from the E1/E7 test client configuration.
- Observed check not met: runtime_errors (211 errors, 2 repeated warnings; classified in section 3.3).

**Regressions.** From the verification: 0 passed, 0 failed, 0 not run, of 0 regression scenarios; the register holds 0 regressions. No REG id failed (a bug that came back) and no REG id is without a scenario. Candidate regressions (build bugs of section 3 not yet in the register), each with the failing scenario or check and the right behaviour:

1. Malformed `Accept` 500s; failing check ST121 on ten operations; right behaviour 406 problem+json per D63, never 5xx.
2. ST101 500s on POST /vocabularies, POST /external-vocabularies, POST /vocabularies/searches, POST /vocabularies/{vocabularyName}/versions; right behaviour a decided 4xx.
3. Keyboard access to the status dialog; failing scenario "The status dialog is operable by keyboard"; right behaviour a keyboard-reachable dialog per D209, Q6, NFR-10.
4. List page reset by the filter debounce; failing scenario "The list uses server pages of twenty rows"; right behaviour stable server paging per D22, D34, D115.
5. 414 answered after 401; failing scenario "An excessively long URL gets 414 problem json"; right behaviour per the owner answer to R-2 (414 problem+json per D158/D178 if ruled before authentication).

## 7. New spec gaps

Questions for the owners that steps 20 to 30 did not raise (numbered for step 30 as findings R-nnn):

- **R-1.** D121 versus D169: does the 64-part limit count the parts the servlet container itself drops (empty or absent names), which D121 says are judged as absent and which the build may not parse itself? If yes, how may the build count them without an own multipart parser?
- **R-2.** Do the 414 (URL too long) and 431 (headers too large) rejections come before or after the 401 authentication check? D51 and D63 put authentication first for other checks; D158 and D178 promise 414/431 without conditioning on authentication.
- **R-3.** What does "closing the dialog" in D209 mean: a visible close (X) button, and with which accessible name, or the backdrop and Escape? Where must focus sit?
- **R-4.** For a signed-in user with neither role, which screen shows after login and how is the D18 message presented (an alert on the list, or a `/forbidden` page)? D16 and D18 are silent.
- **R-5.** Which keyboard model must the row Actions menu follow (arrow keys per the ARIA menu pattern, or Tab through plain buttons), and in which item order?
- **R-6.** The published OpenAPI documents no 401 or 403 responses (fuzz ST103 on nine checks). Should the contract carry them? D39/D79 record other contract differences but not this one.
- **R-7.** Shall the build configure graceful shutdown (`server.shutdown: graceful` plus a compose stop timeout), so MACH-09 and the QUALITY.md claim become true? (70c finding.)
- **R-8.** Which security events must the component log itself (401, 403, 413, 500 with correlation id), separate from the platform audit trail of D185? The THREATS.md alert metrics do not exist. (70c finding, OWT-A09.)
- **R-9.** Shall D87 require the SHACL shapes and the LDM diagram, or drop them from D87? A promised but missing deliverable is worse than none. (70c finding, DATA-03.)
- **R-10.** The served contract advertises an https servers URL while every hop is plain HTTP (D185). Shall the factory build mark that URL as a production placeholder, or decide the transport? (70c finding, OWT-A04, ARCH-17, OWA-API8.)
- **R-11.** Shall the rules forbid secret defaults in code? `AppProperties.java` carries defaults for `STORE_*_PASSWORD` while `stack.sh` already generates secrets. (70c finding.)

## 8. Compared with earlier runs

RUN.json names the earlier runs. This run is a benchmark control run with the locked msds1 suite plus 3 scenarios (329 scenarios), so scenario counts are not directly comparable with the earlier suites.

- run13 (21 Nov 2026): recorded in RUN.json as "551 of 552 cases" (no passed/failed/not-run split is recorded there, so I quote it as given); Q1 missed once (list p95 347 ms); axe 0 violations; 1 build bug (D76 multipart limit, now D169). This run also misses Q1 on the list (p95 360 ms against 300 ms) and has axe 0 violations, but more open build bugs (the fuzz 500s, the keyboard menu, the page reset).
- run12 (20 Nov 2026): "466 of 470 cases", Q1 met (list p95 280 ms), axe 0 violations, 2 build bugs (D158, D52/D76) and 1 test bug. Trend on the list p95 at load: 280 ms (run12), 347 ms (run13), 360 ms (this run), against the 300 ms target. D158 and D52/D76 appear again in this run's failure list in new forms (the 414 order question, the 64-parts question).
- run11 (20 Nov 2026): "547 of 549 cases after the API rerun (harness tag defect)", Q1 met, axe 0 violations, 1 build bug (D18). D18 appears again here (the neither-role UI scenario, now sorted as a spec gap on the landing page).
- run10 to run1 are listed in RUN.json for history (527 of 530, 476 of 479, 463 of 465, 420 of 424, 428 of 432, 463 of 468, 379 of 386, and run1 with 74 of 74 API and 22 of 22 UI scenarios of its own suite); I did not compare them in detail.

=== SUMMARY ===

Run visctl1 built the Simpl-Open vocabulary-manager (Spring Boot 4.1.4, Fuseki, Keycloak, Vue 3 UI, nginx) against the locked msds1 suite of 329 scenarios. Verification: 314 passed, 8 failed, 7 not run, of 329 (320/8/1 including the separate store-down run, which passed 6 of 6). 80 of 85 live criteria pass all their scenarios; every criterion has a scenario and code. Acceptance verdict: NOT GOOD ENOUGH, because fuzzing caused 14 server errors (malformed Accept headers return 500 on ten operations; four POST operations return 500 for an unidentified cause) plus 33 other findings. The fix round fixed 35 of 43 failures and broke none; 8 remain: 2 build bugs (keyboard-inoperable Actions menu; list page reset by a filter debounce), 2 test bugs (free-text label "All statuses"; exact-URL assertion vs the #versions fragment) and 4 spec gaps (D121 vs D169 part counting; 414 vs 401 order; D209 close controls; landing page for role-less users). Q1 missed at design load (list p95 360 ms vs 300 ms) and the load harness then crashed, so no load.json. Own coverage 96.3% line / 93.9% branch. Trivy: 0 CRITICAL everywhere; HIGH remain in backend (2), proxy (9), fuseki (19), keycloak (1), all accepted with reasons, plus 1 unexplained HIGH on an unidentified fs target. Stack check not run (no technology_stack). 0 unstable scenarios, 0 regressions. Eleven new owner questions (R-1 to R-11) are listed for step 30. Assumptions: the page-reset and keyboard causes were read from code, not reproduced live; runtime-errors.md was read via its summary tables; no SUITE-REVIEW.md exists in this run.