# Build report: vocabulary-manager, simpl-open-vocabulary-manager-msds1

## 1. In short

The build delivers the Vocabulary Manager: a Java 21 Spring Boot 4.1.3 backend, Apache Jena Fuseki 6.4.0 store, Keycloak 26.8.4 identity provider, and a Vue 3, PrimeVue and TailwindCSS UI behind nginx. It implements the 19 contract operations and the decided internal and external vocabulary behaviour, with backup, restore and compaction scripts and its own backend, UI and Playwright tests.

On the merged suite results it scores 318 passed, 1 failed, 7 not run, of 326 scenarios. 84 live criteria pass all their scenarios, and 157 decisions have all their scenarios passing. There are 0 regressions, 0 axe violations, 0 CRITICAL scan findings and 31 accepted HIGH findings.

Acceptance is **NOT GOOD ENOUGH**, because the blocking `server_errors` check is not met: fuzzing found 9 server errors, all from malformed multipart requests returning 500. The single failed scenario is a test bug in the 64-part limit scenario. The build is functionally close, but it needs a patch for malformed multipart handling, the missing fuzz known list, contract alignment and the test and load harness faults before it can pass the bar.

## 2. Results

**Scenarios:** 318 passed, 1 failed, 7 not run, of 326 (97.5% passed). The same result was reproduced in the second run.

### By feature

| Feature | Passed | Failed | Not run | Total |
|---|---:|---:|---:|---:|
| Register, search, download and remove external vocabularies | 33 | 0 | 0 | 33 |
| Enforce decided request and upload limits | 23 | 1 | 0 | 24 |
| Secure every operation and preserve the HTTP contract | 91 | 0 | 0 | 91 |
| Status changes, access control and external vocabularies in the UI | 16 | 0 | 0 | 16 |
| Respond when the vocabulary store is unavailable | 0 | 0 | 6 | 6 |
| Validate vocabulary content and references during creation | 33 | 0 | 0 | 33 |
| Create a vocabulary through the API | 13 | 0 | 0 | 13 |
| Vocabulary creation, update and validation in the UI | 21 | 0 | 0 | 21 |
| Vocabulary list, details and downloads in the UI | 14 | 0 | 0 | 14 |
| Query vocabulary metadata, history, content and search results | 52 | 0 | 1 | 53 |
| Create and change vocabulary versions | 22 | 0 | 0 | 22 |

### By tag kind

A scenario with several tags is counted once in each applicable kind.

| Tag kind | Passed | Failed | Not run | Total |
|---|---:|---:|---:|---:|
| criterion | 125 | 0 | 1 | 126 |
| decision | 318 | 1 | 7 | 326 |
| quality | 53 | 1 | 0 | 54 |
| rule | 262 | 1 | 6 | 269 |
| negative | 208 | 1 | 7 | 216 |
| ui | 51 | 0 | 0 | 51 |
| wip | 0 | 0 | 1 | 1 |
| store-down | 0 | 0 | 6 | 6 |
| regression | 0 | 0 | 0 | 0 |

### Criteria and decisions

**Criteria:** 85 live criteria, all 85 covered by at least one scenario. In result terms: 84 passing all their scenarios, 0 with a failing scenario, 1 not run, of 85. The one non-passing criterion is `SIMPL-18162/AC4`; its only scenario, `An internal list error returns 500 with problem details`, is `@wip` under D179.

**Decisions:** 157 all scenarios passing, 10 covered but not fully passing, 57 with no scenario, of 224; 167 have at least one scenario. The 10 covered but not fully passing are D17, D44, D48, D52, D103, D134, D162, D169, D179 and Q2. D52, D169 and Q2 share the one failed scenario; the other seven have skipped scenarios. **Rules tested:** 20.

The scenario inventory in `tests/work/COVERAGE.md` matches the 326 expanded scenarios and the tag counts above. It was written before the repair round; its findings on D209 Cancel focus, the 404 alert detail and D65 issue locations were addressed by that round, while its D158/D178 threshold finding remains open.

## 3. Failures

### Failing scenario

- **`More than 64 parts returns one body issue before unknown-field checks`** (feature `Enforce decided request and upload limits`, `features/limits.feature:124`, tags `D52 D169 Q2 NFR-04 negative BLG-err-problem`). The request sends four normal form fields (including `unknown`), 60 additional empty-name parts and the vocabulary file. The build returns 400 with one `schemaViolation` issue for `unknown`. The scenario expects one `body` issue under D169.
- **Cause: test bug (the suite misreads D121).** D121 says a part with an empty name is ignored by the container and the request is judged without it. Tomcat drops the 60 empty-name parts, so the service sees 5 parts, not more than 64, and the D52 unknown-field check correctly runs first. A 65-part request with non-empty part names returns the D169 body issue; the code writer reproduced 65 and 1001 part requests and the build added tests for them. The scenario needs more than 64 non-empty parts.
- Step 45 flagged this scenario as SR-09 for a weak exact-one-issue assertion. The test writer fixed the helper and kept the scenario, but did not change the empty-name filler. The scenario therefore still fails a correct build. D169 says 'more than 64 parts' while D121 says empty-name parts are ignored; if the owner meant raw parts, that is a spec question, listed in section 7.
- This is not a build reading gap: the build follows the available decisions D121 and D52.

### Fix round

One repair round ran. The before-fix reports contain 306 passed, 13 failed, 7 not run, of 326 scenarios (9 API failures and 4 UI failures). The round fixed 12 of them: `A fifth simultaneous large upload gets the decided 503`, `An excessively long URL gets 414 problem json`, `Negotiated responses carry Content-Type and Vary Accept`, `S3 reports each dual-use property once at its resource`, `S4 compares language tags case-insensitively and writes the lower-case tag`, `S4 treats two untagged preferred labels as duplicates`, `S5 returns one issue per resource for multiple disjoint pairs`, `More than 1000 validation issues are truncated in file order`, `Semantic submit reports every error and allows correction`, `Confirmed status changes show the new status and notification`, `A missing vocabulary status change shows one alert and changes nothing`, and `The list uses server pages of twenty rows`.

The round left 1 failure: `More than 64 parts returns one body issue before unknown-field checks`, because the code writer judged it not a build bug and D121 supports that reading. No scenario that passed before the fix failed after it. The fix and post-fix merged results differ only by 12 failed-to-passed changes; all 7 not-run scenarios stayed the same. RUNLOG records an owner-approved suite reseal before the fix because step ui had run outside the engine loop; no scenario was edited by hand.

### Fuzz findings

Fuzzing ran 20 operations and produced 35 failed checks. 12 were matched to decisions and 23 are reported as findings. Of those 23, 9 are server errors and 14 are expected decision or contract differences that the fuzz known list did not suppress. The input did not contain the `fuzz-known.yaml` named by D79 and D203 (BUILD-LOG assumption 5).

**Build bug, 9 findings.** The build returns 500 on malformed multipart bodies or malformed multipart Content-Type:
- `POST /external-vocabularies`, ST101 Server error, 500 (case HXipzh).
- `POST /vocabularies`, ST101 Server error, 500 (case dN5cDY).
- `POST /vocabularies/{vocabularyName}/versions`, ST101 Server error, 500 (case BK9i24).
- `GET /content/{vocabularyName}`, ST102 Server error on undeclared request Content-Type, 500 (case arLHZQ).
- `GET /health`, ST102, 500 (case xqKvwq).
- `GET /external-vocabularies/{name}`, ST102, 500 (case 1T0cLy).
- `GET /vocabularies/{vocabularyName}`, ST102, 500 (case oADagX).
- `GET /external-vocabularies/{name}/content`, ST102, 500 (case bRLZj4).
- `DELETE /external-vocabularies/{name}`, ST102, 500 (case snSbJu).

Cause: an unhandled `MultipartException` reaches `ProblemAdvice.handleUnexpected`, which logs only the exception class name and returns a 500 problem. No decision allows a 500 here. D158 requires every backend answer to be problem+json; the proper rejection for a malformed multipart request is 400 or 415, and the exact choice is an open spec question in section 7. This is the same root as the 70 runtime `MultipartException` errors.

**Contract problem in the OpenAPI, and fuzz list misses D17/D79, 9 findings.** `POST /vocabularies/{vocabularyName}/versions` ST103 401; `GET /content/{vocabularyName}` ST103 401; `GET /content/{vocabularyName}/versions/{version}` ST103 401; and Stateful tests ST103 401 six times. The OpenAPI applies OAuth2 security globally but documents no 401 or 403 response. D17 and D79 require 401 and 403 on secured operations and say fuzzing should treat them as expected. The build behaviour is correct.

**Decision the fuzz list misses, D169 and D51, 3 findings.** `POST /external-vocabularies`, `POST /vocabularies` and `POST /vocabularies/{vocabularyName}/versions` each returned ST201 413 `The request body is larger than 6 MB`. D169 says a request over 6 MB gets 413 whatever its parts, and D51 puts size before shape. The build behaviour is correct; the fuzz known list lacks D169 and D51.

**Contract problem in the OpenAPI, and fuzz list misses D52/D79, 2 findings.** `POST /external-vocabularies/content` returned ST202 400 `Field 'ÅÜØ...' is not supported`; `PATCH /vocabularies/{vocabularyName}` returned ST202 400 `Field '' is not supported`. Both request schemas omit `additionalProperties: false`. D52 requires unknown JSON fields to return 400 even where the contract does not say so. The build behaviour is correct; the contract needs updating and the fuzz list lacks D52 and D79.

Only the 9 server errors are build bugs. Of the other 14, 11 come from the OpenAPI contract omissions (9 missing 401 and 2 unknown fields) and 3 are the D169 size-first rule; all 14 should have been suppressed by the missing `fuzz-known.yaml`. The step 45 review flagged SR-09 (the 64-part scenario), which the test writer kept; it is the test bug above. SR-25 (fifth upload) and SR-19 (query parameter count) were also kept, and their open questions are in section 7.

### Runtime errors

The runtime check read 86,383 log lines across the api, ui and fuzz windows. `partly_read` and `not_read` are empty, so no log was only partly read. There were no stub errors.

| Service | Kind | Lines | Window | Message | Classification |
|---|---|---:|---|---|---|
| backend | error | 70 | fuzz 70 | `ProblemAdvice: Unexpected failure: MultipartException` | Build bug that no suite test caught, a candidate regression. It is triggered by the fuzz malformed multipart cases above and should be a 400 or 415 problem, not 500. |
| keycloak | warning | 262 | api 262 | `[TokenEndpoint.full-scope-allowed] ... This client switch is deprecated` | Caused on purpose by the API suite's token requests (for example `Registration returns metadata and supports normalized content lookup and deletion`) using the E1 test clients. `keycloak/realm-simpl.json` omits `fullScopeAllowed`, so Keycloak defaults it on. It is a deprecation warning, not a failed request. |

## 4. Traceability

The build's `TRACEABILITY.md` maps all 85 live acceptance criteria to implementation and its own tests.

- Live criteria with a passing scenario: 84, 98.8%.
- Live criteria with a scenario at all: 85, 100%.
- Live criteria with code according to `TRACEABILITY.md`: 85, 100%.
- Criteria with nothing: none.

The only live criterion without a passing scenario is `SIMPL-18162/AC4`; its only scenario is not run (`@wip`, D179). `TRACEABILITY.md` contains one extra row, `SIMPL-393/AC1`, which is not a live criterion in `ids.json`; all 85 live criteria have implementation and own-test entries.

## 5. Quality of the build

### Quality targets

`NFR-13` requires target, measured value and verdict, or a reason when a target is not measured. The table below gives the six Q targets; Q3 availability is not measured under D191, and the independent stack and coverage checks have no configured target.

| Target | Target statement | Measured value from step 70 and build reports | Verdict |
|---|---|---|---|
| Q1 response time and throughput | At Q4 design load: read p95 at most 300 ms; create or new version p95 at most 3 s up to 1 MB and 30 s at 5 MB; 20 reads/s and 1 write/s sustained with no errors. | `load-throughput.json`: 300.3 s, 20 users, 19.81 reads/s (99.1% of 20) and 0.999 writes/s (99.9% of 1), 0 errors, `offered_rate_met=true` and `full_duration_met=true`. `GET /vocabularies` p95 370 ms and `POST /vocabularies/searches` p95 1400 ms missed the 300 ms target; other reads were 39 to 110 ms; writes were 280 ms and 250 ms. `targets_met=false`. `load-large.json`: one 5 MB create took 18,278 ms, within 30 s; the version leg had 0 requests and `targets_met=false` because the profile aborted with `TypeError: 'int' object is not callable`. `report/load.json` is absent. | **Not met.** The rate and error targets pass, but two read p95 targets fail and the 5 MB profile is incomplete. QUALITY.md's 60 s sample (read p95 17.7 ms) is not the design load. |
| Q2 limits | Each limit of D15, D22, D37, D38, D56, D71 and D76 enforced with a defined error and tested at the limit and above. | 43 Q2 scenarios passed and 1 failed (the 64-part test bug). The build returns the D169 `body` issue for a real 65-part request with non-empty part names; the build's own tests cover 65 and 1001 parts. | **Met on build behaviour.** The one Q2 failure is the test bug above. |
| Q3 availability and recovery | 99.5% availability in office hours; RTO 30 minutes; RPO 24 hours; daily backup outside the host; restore count check; backup and restore round trip every build. | Availability is not measured (D191 says `Availability: not measured; needs production monitoring`). QUALITY.md reports a 9 s backup and restore round trip and a daily backup with RPO 24 hours. | **Availability not measured; recovery reported met.** |
| Q4 design load and scaling | 20 concurrent users, 1000 vocabularies with 20 versions each, files up to 5 MB, 10 consuming services searching, and two or more backends on one store. | The throughput profile ran 20 users for 300.3 s and the harness default seed is 1000 vocabularies with 20 versions. The combined `load.json` is absent and the large profile aborted. Two backend instances pass the build's smoke check. No 10-service consumer load is shown. | **Partly measured; full Q4 is not established.** |
| Q5 maintainability | Backend line coverage at least 80% and branch coverage at least 60%; no HIGH or CRITICAL in own images and dependencies; at most one store query per upload. | Backend line 94.16% and branch 84.47% (JaCoCo); UI lines 88.3% and branches 82.63% (Vitest). `work/` dependency scan is 0 HIGH and 0 CRITICAL. Images have 31 HIGH and 0 CRITICAL, all base OS packages or a Java package with no fixed version, listed under D175. One reference lookup query per upload is reported. | **Met on build evidence under D175; independent coverage check is not measured because build.yaml sets no `quality.line_coverage_min`.** |
| Q6 accessibility | WCAG 2.1 AA: no axe violations on the list, details and both form pages; every action reachable by keyboard. | 0 axe violations on 6 pages; 51 UI scenarios passed; the build's 16 Playwright tests passed. | **Met.** |

Assumption: I treat `load-throughput.json` as valid measured evidence for Q1 because it records a full 300.3 s run with 20 users and 0 errors. `report/load.json` is missing because the later large profile failed with the harness TypeError, not because the throughput run was incomplete.

### Own tests, coverage and mutation score

The build reports 92 backend tests, 96 UI unit tests and 16 Playwright end-to-end tests, all passing. Backend coverage is 94.16% line and 84.47% branch. UI coverage is 88.3% line and 82.63% branch. The independent `report/coverage.md` says not checked because there is no `quality.line_coverage_min` in build.yaml or project.yaml, so the acceptance `coverage` check is observed and not measured. No mutation score was measured; there is no PIT or Stryker report.

### Suite review

`SUITE-REVIEW.md` reviewed 267 scenarios and recorded 27 findings: 4 blocker, 11 major and 12 minor. The test writer answered 25 as fixed and rejected SR-19 (no D158/D178 threshold) and SR-25 (D92 per-instance upload slots against Q4 multiple backends). Both rejected points are still open spec questions in section 7. The UI step later expanded the suite to 326 scenarios.

### Reuse

`REUSE.md` records reused products per capability (Keycloak and OIDC, Nimbus, Spring Boot and Tomcat, Jena and Fuseki, Jackson, Resilience4j, Micrometer, Vue, PrimeVue, TailwindCSS, oidc-client-ts, nginx, JUnit, JaCoCo, Vitest, Playwright, axe-core, Trivy), the catalogue items not used with a reason, and the named patterns used. Its D93 section explains why own request validation code is used instead of an OpenAPI request validator.

The 70c review gives every REUSE rule it lists a met verdict: REUSE-01, REUSE-02, REUSE-03, REUSE-04, REUSE-05, REUSE-06, REUSE-07 and REUSE-09. REUSE-08 is a tool check outside that review. The one reuse criticism is that `QueryParams`, a 137-line hand-written parser and encoder for the standard URL query format, has no per-component D93 row naming the product it could have reused. That touches REUSE-02 and the D93 record requirement.

### Main 70c findings and disagreements

The 70c design review covered 160 rules: 114 met, 21 partly, 7 not met and 18 not applicable. By level, MUST was 42 met, 12 partly, 1 not met and 3 not applicable; SHOULD was 72 met, 9 partly, 6 not met and 15 not applicable.

The five most important 70c findings are:

1. **SEC-X01 (MUST) is not met and not recorded.** A missing store credential does not stop the component at start-up. `AppProperties.java:53` defaults `STORE_UPDATE_PASSWORD` to empty and `StoreClient.java:51` builds an empty Basic credential, so every store call fails with 500 at runtime.
2. **ARCH-07 (MUST) is only partly met.** Only the backend scales to two instances. Fuseki and Keycloak are single containers, and no document states this single point of failure.
3. **DATA-17 / D87 are not met.** The logical data model has tables but no diagram; DATA-17 asks for a UML class diagram and D87 asks for one diagram.
4. **Security logging is thinner than claimed.** `ProblemAdvice.handleUnexpected` logs only the exception class simple name, so a 500 cannot be diagnosed from logs alone (CODE-20 partly). The review's main finding also says SEC-12 and SEC-13 are neither implemented nor listed as deviations; its rule table marks SEC-12 not met and SEC-13 not applicable.
5. **`QueryParams` has no per-component D93 reuse row**, touching REUSE-02 and D93.

The disagreements with the build's own documents are: SEC-X01, ARCH-07 and DATA-17/D87 are not acknowledged in `DEVIATIONS.md`, `REUSE.md` or `QUALITY.md`; `QUALITY.md`'s logging story is better than the code for CODE-20; `REUSE.md` has no D93 row for `QueryParams`; the build records OPS-37 as not met under D95 while 70c judges it partly met because the checks exist and only the pipeline wrapper is absent; and the build is harsher than needed on the Q1 sample and on OWT-A02, which 70c says is clearly in place.

The 70c next-run list includes adding a start-up credential check for SEC-X01, naming Fuseki 6.4.0 or later in D193, reconciling D176 with D82, naming a diagram format in D87, putting store HA in the decisions, recording SEC-12 and SEC-13, logging the stack trace in `ProblemAdvice`, adding a D93 row for `QueryParams`, and providing a direct TDB2 seed for the D99 load.

### Deviations from the rules

`DEVIATIONS.md` records these rule deviations by decision:

| Decision | Rule ids | What the build does instead |
|---|---|---|
| D48 | API-46 | Uses `urn:problem-type:belgif:...` for 400, 404, 500 and 503, and `urn:problem-type:simpl:...` for the other problem types. |
| D105 | CODE-21, CODE-52, SEC-11 | Uses Spring Boot JSON logging and does not ship logs to a central service. |
| D135 | CODE-11 | Uses no Java interface for single-implementation classes. |
| D164 | OWT-A07 | Validates tokens but does not limit repeated token failures in the local stack. |
| D185 | OWT-A04, API-25, ARCH-17, OWT-A09 | Local HTTP, platform encryption at rest, platform alerting. |
| D131 | OPS-11 | Secrets are generated into `.env` rather than Kubernetes Secrets or Vault. |
| D95 | OPS-33, OPS-35, OPS-37 | No CI pipeline runs the local checks. |
| D95, D175 | OWT-A03 | No blocking CI gate; remaining base image HIGH findings are listed with reasons. |

Decisions recorded as not implemented exactly as written are D176 (no receipt objects; conditional `vm:lastChangeId` token instead), D193 (Fuseki 6.4.0 instead of 6.2.0, with `/$/**` restricted to the admin user), Q1 full D99 load (not run inside the build), Q3 availability (not measured under D191) and D179 (no 500 fault injection; the `@wip` scenario remains).

The 70c review adds gaps that are not in `DEVIATIONS.md`: SEC-X01 MUST not met, ARCH-07 partly met, DATA-17 not met, CODE-20 partly met, SEC-12 not met and not listed, DATA-25 partly met (no index declaration for the D188 sort key), and CODE-33 partly met. SEC-X01 and DATA-17 are rules in `rules.json`, so they are build reading gaps, not spec gaps: the build had the rules and did not implement or record them.

### Scans

The independent scan summary reports these HIGH and CRITICAL counts:

| Target | CRITICAL | HIGH |
|---|---:|---:|
| deps | 0 | 0 |
| quay.io-keycloak-keycloak-26.8.4 | 0 | 1 |
| vm-factory-run14-msds1-backend-1.0.0 | 0 | 2 |
| vm-factory-run14-msds1-store-1.0.0 | 0 | 19 |
| vm-factory-run14-msds1-ui-1.0.0 | 0 | 9 |
| **Total** | **0** | **31** |

`SECURITY-SCAN.md` says the build started with 32 CRITICAL and 103 HIGH across the filesystem and images. It fixed the Tomcat 11.0.27 CVE in the filesystem scan, upgraded Tomcat to 11.0.29, derived the store image from Fuseki 6.4.0 without the Silk plugin (clearing 30 CRITICAL and many HIGH), upgraded Keycloak to 26.8.4, and refreshed the backend base digest. It reports the remaining 31 HIGH as OS packages of current base images or a Java package with no fixed version, each listed with a reason under D175. The independent counts match exactly: 0 CRITICAL and 31 HIGH.

Semgrep reports 8 WARNING findings. gitleaks was not run and Opengrep was not run. SonarQube did not come up within 420 s, so Sonar was not run. The acceptance `security` check is observed and met, with 0 new findings since the start of the cycle.

## 6. Technology stack, stability, acceptance and regressions

### Technology stack

`report/stack.md` says: `No technology_stack in build.yaml or project.yaml: not checked.` There are therefore no stack checks to mark as matches or mismatches. The acceptance table records the stack check as observed and not measured, so it is not blocking. For context, the build uses Spring Boot 4.1.3, Java 21, Fuseki 6.4.0, Keycloak 26.8.4, Vue 3.5.48, PrimeVue 5.0.6, TailwindCSS 4.3.5 and nginx 1.31.11. PrimeVue and Tailwind are allowed by D167, and Fuseki 6.4.0 is the D193 deviation; neither was a check failure.

### Stability

There are 0 unstable scenarios. The second run reproduced all 326 results: 318 passed, 1 failed, 7 not run, of 326. No scenario changed status, so no scenario needs a test or build attribution.

### Acceptance

**Verdict: NOT GOOD ENOUGH.** Made by: factory alone (no hand fix recorded).

| Check | Blocking | Result | Detail |
|---|---|---|---|
| regressions | yes | met | 0 of 0 regression scenarios passed |
| server_errors | yes | NOT MET | 9 server errors, 23 other fuzz findings |
| criteria | yes | met | 84 of 85 live criteria with a scenario pass all their scenarios (98.8 %, minimum 90 %); 0 live criteria have no scenario |
| stack | observed | not measured | technology stack: not checked (no technology_stack in project.yaml: not checked) |
| coverage | observed | not measured | own line coverage: not checked (no quality.line_coverage_min: not checked) |
| interfaces | observed | not measured | interfaces: not checked (not checked: no WireMock mappings, no stub journal read (0 tried) and no neighbour contract in the input) |
| size | observed | not measured | size: not checked (9145 own lines, 85 criteria, 107.6 lines per criterion (no target: not checked, reported only)) |
| runtime_errors | observed | NOT MET | runtime errors: 1 different errors (70 log lines) and 1 repeated warnings in the service logs during api, ui, fuzz (report/runtime-errors.md) |
| unstable | observed | met | 0 unstable scenarios |
| security | observed | met | Semgrep 8 (WARNING 8); gitleaks not run; Opengrep not run; 0 new since the start of the cycle |

In three-number form, the regressions line is 0 passed, 0 failed, 0 not run, of 0 regression scenarios, and the criteria line corresponds to 84 passing, 0 failing, 1 not run, of 85 live criteria. The acceptance file has no 'cannot verify' line: `acceptance.json` has `cannot_verify` false and an empty reasons list. The Definition of Done in `acceptance.md` is not met: its criteria item is NOT MET (84 live criteria pass all their tests, 1 does not, and 0 have no test), fuzz robustness is NOT MET, coverage and stack are not measured, static analysis is not checked, and five items are left for a person to confirm.

### Known issues

| Issue | Sort | Severity (build bugs only) |
|---|---|---|
| Malformed multipart Content-Type or body returns 500 and causes the 9 fuzz server errors and 70 runtime errors. It should return 400 or 415 problem+json. | Build bug | High (acceptance-blocking) |
| SEC-X01: a missing store credential does not stop start-up; `STORE_UPDATE_PASSWORD` defaults to empty and store calls fail with 500. | Build bug | High (MUST) |
| Q1 performance: in the partial step 70 throughput profile, `GET /vocabularies` p95 was 370 ms and `POST /vocabularies/searches` p95 was 1400 ms against the 300 ms target; no D188 sort index is declared. | Build bug | Medium |
| CODE-20: `ProblemAdvice.handleUnexpected` logs only the exception class for unexpected 500s, without message or stack. | Build bug | Medium |
| DATA-17 / D87: the logical data model has no UML class diagram. | Build bug | Low |
| SEC-12: no authorisation gateway, and no entry in `DEVIATIONS.md`; the 70c summary also names SEC-12 and SEC-13. | Build bug | Low |
| `More than 64 parts returns one body issue before unknown-field checks` uses 60 empty-name parts that D121 ignores, so the request has 5 parts and cannot test D169. | Test bug | Not applicable |
| The load harness sets `LargeUser.wait_time = 1`, an integer, so Locust raises `TypeError: 'int' object is not callable`; no `load.json` is written and the large profile is incomplete. | Test bug | Not applicable |
| The published OpenAPI lacks 401 and 403 responses and `additionalProperties: false` on two request schemas, contrary to D17, D39, D52 and D79. This causes 11 fuzz findings. | Spec gap | Not applicable |
| `fuzz-known.yaml`, named by D79 and D203, is absent from the input; 14 decision-expected checks (9 401s, 2 unknown fields, 3 size-first 413s) are reported as findings. | Spec gap | Not applicable |
| D169 does not say whether empty-name parts ignored under D121 count toward the 64-part limit, or what servlet container part and parameter caps apply. | Spec gap | Not applicable |
| D176 requires status-change receipts and cleanup, while D82 uses the conditional `vm:lastChangeId` token; the build stores no receipts. | Spec gap | Not applicable |
| D193 names Fuseki 6.2.0, while the build uses 6.4.0 to clear 30 CRITICAL image findings. | Spec gap | Not applicable |
| D92 caps four upload slots per backend while Q4 allows two backends; the scenario kept after SR-25 cannot guarantee a 503 across a load-balanced URL. | Spec gap | Not applicable |
| ARCH-07: no decision states whether Fuseki and Keycloak must be highly available or that the risk is accepted. | Spec gap | Not applicable |
| D158 and D178 do not state the exact URL or header size thresholds; the suite uses configurable values. | Spec gap | Not applicable |
| Keycloak logs the deprecated full-scope-allowed client switch 262 times during the API suite's token requests; `realm-simpl.json` omits `fullScopeAllowed`. | Environment | Not applicable |
| 31 HIGH base image findings remain, accepted under D175; 0 CRITICAL. | Environment | Not applicable |
| Availability is not measured under D191. | Environment (accepted) | Not applicable |

### Regressions

The verification regression register is empty: 0 regression scenarios, 0 passed, 0 failed, 0 not run, of 0. No REG id failed and no REG id is without a scenario. No `REGRESSIONS.md` was supplied in the input.

**Candidate regressions from section 3 not yet in the register:**

- **Malformed multipart returns 500.** This is not caught by any suite scenario. It fails in fuzzing at ST101 on `POST /external-vocabularies` (HXipzh), `POST /vocabularies` (dN5cDY) and `POST /vocabularies/{vocabularyName}/versions` (BK9i24), and at ST102 on `GET /content/{vocabularyName}` (arLHZQ), `GET /health` (xqKvwq), `GET /external-vocabularies/{name}` (1T0cLy), `GET /vocabularies/{vocabularyName}` (oADagX), `GET /external-vocabularies/{name}/content` (bRLZj4) and `DELETE /external-vocabularies/{name}` (snSbJu). The right behaviour is a 400 badRequest or 415 unsupportedMediaType problem response, never 500.

## 7. New spec gaps

These are questions for the owners that the steps 20 to 30 owner questions did not raise. Each should go back to step 30 as a new `R-nnn` finding.

1. **D169 and D121 part counting.** Should empty-name parts that D121 says the container ignores count toward the 64-part limit in D169? The failed scenario `More than 64 parts returns one body issue before unknown-field checks` sends 60 empty-name parts and expects the D169 body issue; under D121 the service sees only 5 parts.
2. **D169 servlet container limits.** What servlet container part and parameter limits should apply? The fix round had to raise Tomcat's limits to 100000 because the default 1000-part cap returned 413 before the 64-part check. FIX-ROUND records this as a new spec gap.
3. **Malformed multipart status.** Should a malformed multipart Content-Type or unreadable multipart body return 400 badRequest or 415 unsupportedMediaType? D158 covers server refusals and D169 covers part limits, but neither settles this. The build currently returns 500.
4. **Missing `fuzz-known.yaml`.** D79 and D203 rely on `fuzz-known.yaml`, but the file is not in the input. Should the owners publish it, and should it list the D17/D39 401 and 403 responses, D52 unknown fields, D169/D51 size-before-shape 413s and D203 int32 limits? Without it, 14 expected checks count as findings.
5. **D176 against D82.** D176 requires status-change receipts and their cleanup, but the build uses D82's conditional `vm:lastChangeId` token and creates no receipts. Should D176 be rewritten to the token model, or are receipt objects still required?
6. **D193 Fuseki version.** D193 names Fuseki 6.2.0, but its 30 CRITICAL image findings forced Fuseki 6.4.0. Should D193 name 6.4.0 or later?
7. **D188 index and Q1.** D188 says list paging uses an index on the sort key, but the store configuration does not declare one, and step 70 measured list p95 370 ms and search p95 1400 ms against the 300 ms target. What index configuration and load shape should Q1 and D188 require?
8. **D92 and multiple backends.** D92 caps four upload slots per backend, while Q4 allows two backends on one store. Should the 503 admission limit be per instance or cluster-wide? The suite review flagged this as SR-25 and the test writer kept the scenario.
9. **ARCH-07 store and identity-provider HA.** What is the accepted position on Fuseki and Keycloak being single points of failure? The backend scales, but no decision states store or identity-provider high availability or records an accepted risk.
10. **D87 diagram format.** D87 asks for one diagram and DATA-17 asks for a UML class diagram, but the logical data model has tables only. Should D87 name a diagram format, for example a mermaid block, or drop the requirement?

Still open from the step 45 suite review, not counted as new here: the exact D158/D178 URL, header and query-parameter thresholds (question 4 of that review) and whether `validationWarnings` must be present on an external registration 201 (question 5).

None of the new questions above is a reading gap. Where a rule or decision already existed, the omission is a build deviation: SEC-X01 and DATA-17 are in `rules.json`; D52 and D169 were available to the build and are implemented. The missing `fuzz-known.yaml` and the unapplied OpenAPI changes are input or contract gaps.

## 8. Compared with earlier runs

RUN.json names run13 as the direct predecessor: 552 cases with 1 not passing, Q1 list p95 347 ms missed once, axe 0 violations, and 1 build bug (D76 multipart limit, now D169). Run12 had 470 cases with 4 not passing, Q1 met with list p95 280 ms, axe 0 violations, 2 build bugs (D158, D52/D76) and 1 test bug. Run11 had 549 cases with 2 not passing after the API rerun, Q1 met, axe 0 violations and 1 build bug (D18). Earlier runs record two backends and 3 build bugs (run10), UI failures D100 and D101 (run9), Q1 throughput missed (run8), design gaps D82 to D87 (run7), 5 MB store write failures D71 (run6), 0 CRITICAL in own targets (run5), 17 CRITICAL (run4), and the run1 baseline of 74 API and 22 UI scenarios of its own suite.

This run has 326 scenarios: 318 passed, 1 failed, 7 not run. It is NOT GOOD ENOUGH on the blocking `server_errors` check. Q1 list p95 370 ms is worse than run13's 347 ms and run12's 280 ms, and search p95 1400 ms is a new miss. Axe remains 0 violations. CRITICAL findings are 0, improved over run4's 17 and over the 30 store CRITICAL findings this run fixed during its scan rounds, with 31 HIGH accepted. The D76/D169 multipart theme recurs in a new form: malformed multipart now returns 500 instead of being rejected cleanly.

## AI use

Added by the engine (pipeline/run.py), not by an agent. Classification provisional, to confirm against the AI@EC risk-level guidance.

- EU AI Act tier of the system built: minimal
- Data level fed to AI: 1 (Publicly available (PA))
- Providers: ollama-cloud (external-corporate)
- Models used by the agent steps: mistral/mistral-5-flash, ollama-cloud/deepseek-v4.1-flash:1214, ollama-cloud/glm-5.3-flash
- Confirmed by: Barry Nauta, 9 Dec 2026
- Last human eye: this report and the build are AI output until a person has checked them (CNECT condition 6).

© European Union 2026. Some content was created using OpenCode (models mistral/mistral-5-flash, ollama-cloud/deepseek-v4.1-flash:1214, ollama-cloud/glm-5.3-flash).

## Effort

Added by the engine (pipeline/effort.py), not by an agent. People log their own hours (`./factory effort`); the machine's time and cost come from RUN.json.

- People, specifications (shared by every run of the component): 0 h in 0 entries
- People, this run: 0 h in 0 entries
- Machine, this run: 3.2 h of step time, agent cost 2.41 USD (plus Ollama Cloud tokens, billed by Ollama)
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

2808 requests in a probe of 90 s before the test. Requests in the result of the test itself: not named.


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

0 scenarios read, 0 rulings, 0 dropped because a quote was not literally there or the second look did not confirm it, 0 without an answer.

