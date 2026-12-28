# Final report: Simpl-Open vocabulary-manager, run simpl-open-vocabulary-manager-visteps1 (28 December 2026)

## 1. In short

The run built the vocabulary-manager component from the Simpl-Open specs: a Java 21 Spring Boot 4.1.2 backend, an Apache Jena Fuseki 6.4.0 store, Keycloak 26.8.4 for identity, a Vue 3 + Vite + TypeScript UI with PrimeVue (unstyled) and TailwindCSS, and an nginx proxy. Own code is 6045 lines in 64 files. The build covers 85 live acceptance criteria and 224 decisions.

The suite scored **319 passed, 3 failed, 7 not run, of 329 scenarios**. 84 criteria have all their scenarios passing, 1 does not, out of 85 live criteria. The acceptance verdict is **NOT GOOD ENOUGH**: the blocking check `server_errors` is not met because fuzzing produced 10 server errors and 28 other findings.

A fix round ran after the first suite run. It took 43 failures down to 3. It fixed 40, left 3, and broke no scenario that passed before. The 3 left are one spec gap, one test bug and one low-severity build bug. The real blockers are the fuzz server errors: a malformed `Accept` header returns 500 on 8 operations, and two operations have unhandled 500 paths. No test caught either. The load measurement is partial: the throughput profile ran and shows two read operations above the Q1 p95 target; the large profile crashed on a bug in the suite's own locustfile.

Suite provenance: the tests were taken over unchanged from run msds1 plus 3 extra scenarios (RUN.json, suite seal). There is no `tests/review/SUITE-REVIEW.md` in this run and the msds1 directory is now empty, so the step 45 review and the test writer's answers are not available to this report. The test writer's own findings travel in `tests/work/COVERAGE.md`.

## 2. Results

Total: **319 passed, 3 failed, 7 not run, of 329 scenarios** (verification basis: `reports/api.json` + `reports/ui.json`, the post-fix runs).

### Per feature

| Feature | Passed | Failed | Not run | Total |
|---|---|---|---|---|
| Create a vocabulary through the API | 13 | 0 | 0 | 13 |
| Create and change vocabulary versions | 22 | 0 | 0 | 22 |
| Enforce decided request and upload limits | 23 | 1 | 0 | 24 |
| Query vocabulary metadata, history, content and search | 52 | 0 | 1 | 53 |
| Register, search, download and remove external vocabularies | 33 | 0 | 0 | 33 |
| Respond when the vocabulary store is unavailable | 0 | 0 | 6 | 6 |
| Secure every operation and preserve the HTTP contract | 91 | 0 | 0 | 91 |
| Status changes, access control and external vocabularies in the UI | 14 | 2 | 0 | 16 |
| BP02B step files the locked suite did not have | 3 | 0 | 0 | 3 |
| Validate vocabulary content and references during creation | 33 | 0 | 0 | 33 |
| Vocabulary creation, update and validation in the UI | 21 | 0 | 0 | 21 |
| Vocabulary list, details and downloads in the UI | 14 | 0 | 0 | 14 |

The 6 store-down scenarios count as not run here because the verification reads only the api and ui result files. They ran in the dedicated store-down step and all 6 passed (`reports/store-down.json`: 6 passed, 0 failed, of 6). The 1 not-run query scenario is `An internal list error returns 500 with problem details` (SIMPL-18162/AC4, tagged `@wip` per D179: no 500 fault injection exists).

### Per tag kind

Computed from the final result files; a scenario is counted once in each kind it carries.

| Tag kind | Passed | Failed | Not run | Total |
|---|---|---|---|---|
| criterion (SIMPL-*, AC_*) | 127 | 0 | 1 | 128 |
| decision (D*, E*) | 319 | 3 | 7 | 329 |
| quality (Q1 to Q6) | 51 | 3 | 0 | 54 |
| rule (API-*, BLG-*, DDD-*, MACH-*, NFR-*, OWA-*, SEC-*) | 260 | 3 | 6 | 269 |
| negative | 208 | 2 | 7 | 217 |
| ui | 49 | 2 | 0 | 51 |
| a11y | 6 | 0 | 0 | 6 |
| wip | 0 | 0 | 1 | 1 |
| store-down | 0 | 0 | 6 | 6 |
| regression | 0 | 0 | 0 | 0 |

Every scenario carries at least one decision tag, so the decision row equals the total. Suite-time counts in `COVERAGE.md` (criterion 126, decision 326, quality 54, rule 269, negative 216, ui 51, wip 1, store-down 6) differ slightly from the table above because of tag classification at feature level.

### Criteria

85 live criteria. 85 have a scenario (100%). 84 have all their scenarios passing; 1 does not, out of 85. The one is **SIMPL-18162/AC4**: its only scenario is `@wip` and did not run. No criterion has a failed scenario.

### Decisions

224 decisions. 167 have a scenario (75%). 155 have all their scenarios passing; 12 do not, out of 224. Five have a failed scenario: **D52** (12 scenarios, 11 passed, 1 failed), **D169** (8, 7 passed, 1 failed), **Q2** (44, 43 passed, 1 failed), **Q6** (10, 8 passed, 2 failed), **D209** (6, 4 passed, 2 failed). Seven more differ only by not-run scenarios: D17, D44, D48, D103, D134, D162, D179. 57 decisions have no scenario at all, mostly scope, document, deployment and measurement decisions (for example D1, D2, D45, D61, E3, E6, Q3, Q4, Q5, D83, D87, D99, D131, D152, D185).

### Rules

20 rules tested. Failures: **BLG-err-problem** (194 scenarios, 188 passed, 1 failed, 5 not run), **MACH-04** (51, 49 passed, 2 failed), **NFR-04** (43, 42 passed, 1 failed), **NFR-10** (7, 6 passed, 1 failed). Not-run only: BLG-err-sanit (2 scenarios, 0 passed), MACH-08 (2, 1 passed), NFR-07 (3, 1 passed). All other tested rules pass fully (API-12, API-36 to API-39, API-44, BLG-col-paging, BLG-hlth-res, BLG-req-valid, DDD-04, DDD-05, OWA-API3, SEC-05).

## 3. Failures

### 3.1 The three failing scenarios

**1. `More than 64 parts returns one body issue before unknown-field checks`** (limits.feature:124, tags D52, D169, Q2, NFR-04, negative, BLG-err-problem). The scenario sends 65 multipart parts: 4 named fields (one of them `unknown`), 60 parts with an empty name and 1 file. Expected per D169: 400 with one issue in `body` named `body`, before the unknown-field check. Actual: 400 with one issue named `unknown` (the unknown-field issue of D52). Cause: **spec gap**. D169 says more than 64 parts gives the body issue; D121 says a part with an empty name is ignored by the container and the request is judged without it. Tomcat drops the empty-name parts, so the build counts 5 parts and answers the unknown-field issue, which is correct under D121 + D52 and wrong under the suite's reading of D169. The owner question is R-223 (section 7). Note: the fix round claims this was fixed and "verified with named and empty-named parts", but both post-fix runs fail with the same message as before the fix. That claim does not hold in the delivered stack.

**2. `Cancelling a status dialog sends no request -- @1.3`** (status_access_external_ui.feature:39, tags ui, MACH-04, D209, Q6, negative). The example dismisses the dialog with a button named `Close`. The step times out: no such button exists. Cause: **test bug**. D209 names the buttons `Confirm` and `Cancel` and says Cancel, Escape and closing the dialog send no request; it does not name a Close button. D177 says texts no decision fixes are free and tests do not check their wording. The build's `ConfirmDialog.vue` has only Confirm and Cancel; closing happens via Escape or a click on the backdrop. Examples @1.1 (Cancel) and @1.2 (Escape) pass. The test writer's `COVERAGE.md` findings flag the D209 dialog focus problem and the scenarios were kept; no step 45 review document exists in this run to confirm what was flagged there.

**3. `The status dialog is operable by keyboard`** (status_access_external_ui.feature:91, tags ui, MACH-04, Q6, D209, NFR-10). The flow focuses the row button `Actions for <Name>`, presses Enter, ArrowDown five times, Enter, and expects the dialog. The dialog never opens. Cause: **build bug, low severity**. `ActionsMenu.vue` declares `aria-haspopup="menu"` and `role="menu"` with `role="menuitem"` children but implements no arrow-key navigation. The first Enter opens the menu, the arrows do nothing, the last Enter closes it again. The dialog is still reachable by keyboard via Tab, so WCAG 2.1.1 is arguably met, but the ARIA menu pattern the build declares is broken for keyboard and screen-reader users. D209 requires the dialog "reachable by keyboard (Q6)" without fixing the key sequence; R-225 asks the owner to settle this.

### 3.2 The fix round

The first suite run (19:10 to 19:17, reports in `tests/work/reports/before-fix/`) had **43 failures: 279 passed, 43 failed, 7 not run, of 329** (20 in the api run, 23 in the ui run), grouped by the engine into 23 distinct causes. The code writer fixed 13 root causes (FIX-ROUND.md). After the fix, both post-fix runs give **319 passed, 3 failed, 7 not run, of 329**.

- Fixed: **40 of the 43** failures now pass.
- Left: the **3 scenarios of section 3.1**. For the two UI scenarios the fix round repaired the first failed step (the missing `Apply filters` button) but the scenarios still fail later. For the 64-parts scenario the error message is identical before and after. FIX-ROUND.md states all 43 were fixed and verified live; that statement is wrong for these 3.
- Did a fix break a scenario that passed before: **no**. Compared scenario by scenario against the before-fix reports, no scenario that passed before the fix fails after it, and the 7 not-run scenarios are the same 7.

### 3.3 Fuzz findings

Schemathesis against `specs/api/vocabulary_openapi-tier1.yaml`, 20 operations, 30 examples each, seed 1: 32 failed checks, 4 explained by a decision (D9 twice, D37, D19), **28 findings, 10 of them server errors**. The detail strings in `fuzz.json` are truncated by the pipeline (for example `The path value '9223`), so the exact fuzz inputs were only partly read.

Grouped by cause:

- **Build bug, high: malformed `Accept: ;` returns 500** on 8 operations (ST121): POST /external-vocabularies/content, POST /external-vocabulary/searches, POST /vocabularies/{name}/versions, GET /content/{name}, GET /health, GET /external-vocabularies/{name}, GET /vocabularies/{name}, GET /external-vocabularies/{name}/content. D63 decides 406 for any Accept outside the accepted list. The build throws an unhandled exception while parsing the header. No suite scenario sends a malformed Accept, so no test caught it. Candidate regression.
- **Build bug, high: unhandled 500** on POST /vocabularies/searches and PATCH /vocabularies/{name} (ST101, 2 findings). The runtime log confirms `GlobalExceptionHandler: Unhandled error` 12 times on the searches operation and once on PATCH, plus 8 `dispatcherServlet threw exception` lines. The triggering input is not visible in the truncated fuzz details. Candidate regression.
- **Decision the fuzz list misses: 413 on three multipart operations** (ST201 on POST /external-vocabularies, POST /vocabularies, POST /vocabularies/{name}/versions). The fuzz request was both schema-violating and over 6 MB. D51 and D169 decide size before shape: a whole request over 6 MB gets 413 with no issues, whatever its parts. The build's `fuzz-known.yaml` lists D15/D76 for 413, but the step did not attribute these findings to it.
- **Decision the fuzz list misses: unknown fields rejected with 400** (ST202 on POST /external-vocabularies/content, field `ÅÜ...`; PATCH /vocabularies/{name}, field ``). D52 decides 400 for unknown fields even where the schema does not say `additionalProperties: false`; `fuzz-known.yaml` lists D21/D52/D70/D121. The published contract allows these properties; that contract lag is recorded per D39/D79/D203.
- **Decision the fuzz list misses: integer boundary values rejected with 400** (ST202, 6 findings: `9223372036854775807`-style values on GET /external-vocabularies, GET /vocabularies, GET /vocabularies/{name}/versions, GET /content/{name}/versions/{version}, GET /vocabularies/{name}/versions/{version}, PATCH .../versions/{version}, and `The version must be...` on POST /vocabularies/searches). D91 decides every integer is int32; D22 caps pageSize at 100 (the `262425974...` value on GET /vocabularies). The published contract types these as int64. This is a known contract problem per D203, which says `fuzz-known.yaml` lists D91 for integers. **It does not: there is no D91 entry.** That is a reading gap by the build, not a spec gap: D203 was an input the build had.
- **Decision the fuzz list misses: stateful ST202** (`The array 'namespace...`, 400). D38 decides the search array size limits; `fuzz-known.yaml` lists D38. Detail truncated.
- **Contract problem in the OpenAPI: 5 stateful ST103 findings, 401 undocumented.** The published contract does not declare 401 on those operations. The behaviour itself is decided by D17 and listed in `fuzz-known.yaml`. Not a build bug.

### 3.4 Runtime errors

The step read 63741 service log lines during api, ui and fuzz and summarised 198 different errors (1365 lines) and 2 repeated warnings in `runtime-errors.md`. This report reads that summary, not the raw logs. One line per error family and per repeated warning:

- **riot Turtle parse errors, about 190 distinct messages, roughly 1500 lines, almost all during fuzz, 3 during api**: caused by the tests on purpose. The fuzzer sends invalid Turtle as file content, which the build rightly answers 400 per D9. The 3 api lines come from the negative validation scenarios that upload `fixtures/invalid.ttl` (validation.feature:20, external_vocabularies.feature:81). Not a build bug; the volume is Jena RIOT logging rejected input at error level.
- **`GlobalExceptionHandler: Unhandled error on POST /v1/vocabularies/searches`, 12 times, fuzz**: build bug no test caught (fuzz ST101). Candidate regression.
- **`GlobalExceptionHandler: Unhandled error on PATCH /v1/vocabularies/HealthcareVocabulary`, 1 time, fuzz**: build bug no test caught (fuzz ST101). Candidate regression.
- **`dispatcherServlet ... threw exception`, 8 times, fuzz**: same family as the two above. Build bug, candidate regression.
- **proxy 5xx access lines, 22 (21 during fuzz, 1 during api)**: the 21 fuzz lines are the server errors above. The single api line is **unknown**: no api scenario failed and none expects a real 500 (the @wip 500 scenario was skipped); the raw proxy log was not read line by line.
- **Warning: riot `Unicode replacement character U+FFFD in prefixed name`, 443 times, fuzz**: caused by the fuzz on purpose (invalid input).
- **Warning: Keycloak `full-scope-allowed ... deprecated client switch`, 389 times (265 api, 124 ui)**: environment. The E1 test clients carry the deprecated switch and every token request logs it. Not a build bug.

## 4. Traceability

Per `report/verification.md` and the build's `TRACEABILITY.md`:

- Live criteria with a passing scenario: **84, 1 without, of 85** (98.8%). The one without is SIMPL-18162/AC4 (only scenario `@wip`, not run).
- Live criteria with a scenario at all: **85, 0 without, of 85** (100%).
- Live criteria with code according to the build's `TRACEABILITY.md`: **85, 0 without, of 85**. Every story row names backend code, UI code where applicable, and tests. This is the build's own claim; I did not verify each row against the code. The 70c review found record-keeping slips but no criterion without code.
- Criteria with nothing (no scenario, no code): **none**.
- Decisions with a scenario: 167, 57 without, of 224. The 57 are mostly scope, document, deployment and measurement decisions.

## 5. Quality of the build

### Quality targets (Q decisions)

| Target | Target value | Measured value | Verdict |
|---|---|---|---|
| Q1 performance | reads p95 ≤ 300 ms; create/new version p95 ≤ 3 s up to 1 MB, ≤ 30 s at 5 MB (D71); 20 reads/s + 1 write/s sustained | Suite scenario at 5 MB passed. Build's own measurements: create 1 MB p95 1.1 s, 5 MB 10.0 s, download 2 MB 0.33 s. Step 70 throughput load (`load-throughput.json`, 20 users, 300 s): offered 20 reads/s + 1 write/s, achieved 19.95 + 0.999, 0 errors; writes p95 220/240 ms met; **GET /vocabularies p95 510 ms and POST /vocabularies/searches p95 930 ms missed 300 ms**. Large profile crashed after one 5 MB POST at 8354 ms (within 30 s). No `load.json` was written | Partly met: two read operations miss p95 under load; large profile not completed |
| Q2 limits | every limit of D15, D22, D37, D38, D56, D71, D76, D169 with its decided error | 44 scenarios tagged Q2: 43 passed, 1 failed (the 64-parts scenario, spec gap D169/D121) | Not met (1 failing scenario) |
| Q3 availability, backup, restore | RTO 30 min, RPO 24 h; backup, restore, compaction | Not measured in step 70 (operational). Build tested backup/restore/compaction manually (627-triple round trip, refusal path tested). Availability not measured per D191; 70c notes QUALITY.md omits the D191 sentence | Not measured (NFR-13 allows listing with a reason; the reason sentence itself is missing per 70c) |
| Q4 design load | 20 concurrent users, 1000 vocabularies x 20 versions, files to 5 MB, 10 consuming services | Not driven end to end. The throughput profile ran at 20 users; the full seeded shape was not driven; the large profile crashed | Not measured (open measurement recorded in QUALITY.md) |
| Q5 coverage and scans | coverage gates; no HIGH/CRITICAL in own images and dependencies | JaCoCo 97.8% line (2568/2626), 93.5% branch (1113/1191), gates 80/60, per QUALITY.md and FIX-ROUND.md (TRACEABILITY.md's Q5 row says 98.11%/93.49%, inconsistent). `report/coverage.md`: not checked, no `quality.line_coverage_min` set. Trivy: deps 0 HIGH 0 CRITICAL; own images 20 HIGH, 0 CRITICAL, accepted with reasons, shortfall recorded in DEVIATIONS.md | Partly met (coverage gates met per the build; 20 HIGH in own images is a recorded shortfall) |
| Q6 accessibility | WCAG 2.1 AA | axe: 0 violations on 6 pages (`reports/axe.json`). 10 scenarios tagged Q6: 8 passed, 2 failed (the two D209 dialog scenarios) | Partly met |

NFR-13 (MUST: every NFR with a target has a test or measurement in step 70, or is listed as not measured with the reason): 70c verdict **met**. Caveat: the load step failed to write `load.json`, so the Q1 and Q4 measurements are partial.

Mutation score: not measured anywhere in this run.

### Reuse

`REUSE.md` is present with 20 capability rows and 9 pattern rows. The 70c verdicts on the REUSE rules: **REUSE-01 met** (Keycloak + keycloak-js, Nimbus), **REUSE-02 partly** (TurtleDocument.java:29-33 re-parses `@prefix` with a regex over raw text and renders N-Triples literals by hand; a regex match inside a string literal yields a phantom namespace), **REUSE-03 met** (Fuseki, Keycloak), **REUSE-04 met** (OpenAPI, OAuth bearer, JSON, problem+json, SPARQL), **REUSE-05 partly** (no recorded reason for the own JWKS HTTP call instead of simpl-http-client, nor for the own SPARQL-over-HTTP client instead of Jena RDFConnection), **REUSE-06 met** (patterns each trace to a real problem), **REUSE-07 partly** (the graceful-shutdown row cites a compose `stop_grace_period` that does not exist; rows for the own HTTP client, request validation and multipart reader are missing, which D93 requires), **REUSE-09 partly** (ui/src/main.ts patches three PrimeVue BaseStyle methods at runtime, documented in UI-NOTES.md).

### Main 70c findings and disagreements

Five main findings: (1) **D206 not implemented and not recorded**: the operation table and the two nginx Allow maps are hand maintained, no build test compares them with the contract, and DEVIATIONS.md has no row. (2) **REUSE gaps unrecorded** (see above). (3) **Hand-written Turtle prefix parsing** (REUSE-02). (4) **Security events produce no log lines**: 401 and 403 rejections only increment metrics; THREATS.md claims repudiation coverage through logs that do not exist for these paths (OWT-A09 partly). (5) **Record-keeping slips**: the false `stop_grace_period` claim, QUALITY.md omitting the D191 availability sentence, BUILD-LOG.md:21 still saying two backend replicas while compose.yaml:86 defaults to one.

Disagreements with the build's documents are those same items, checked against the code. In the reverse direction none: where the build records a deviation (API-46, CODE-11, CODE-21, CODE-52, SEC-11, OWT-A07, D185 items, D166, D94 trace part), the code matches what the deviation says.

### Own tests, coverage, deviations

Backend: `mvn clean verify` green, 374 tests, JaCoCo gates 80/60 met (97.8% line, 93.5% branch per the build). UI: 115 Vitest tests, ESLint, Prettier green. The engine's own coverage check did not run (no `quality.line_coverage_min` in build.yaml or project.yaml). Mutation score not measured.

Deviations from the rules, with rule ids, all recorded in DEVIATIONS.md: **API-46** (problem type split, decided by D48), **CODE-21, CODE-52, SEC-11** (Simpl log format and ELK shipping, D105), **CODE-11** (interfaces for single implementations, D135), **OWT-A07 part** (failed-token limiting deferred to the gateway, D164), the **D185 platform MUST rules** (TLS, encryption at rest, alerting), **D83 part** (store users can start compaction, D193), **Q5** (20 HIGH in own images). Decision-level deviations: D94 trace part (own filter instead of Micrometer Tracing), D166 (`allowTrace=true`), D158/D178 residual (inputs beyond the raised proxy and connector limits still get the server's default HTML answer).

### Scans

HIGH and CRITICAL per target from `scan-summary.md` (independent Trivy run, 20:08), set against the build's `SECURITY-SCAN.md`:

| Target | CRITICAL | HIGH | Build's SECURITY-SCAN.md |
|---|---|---|---|
| deps | 0 | 0 | 0/0 after fixing the one CRITICAL (Tomcat CVE-2026-118028, overridden to 11.0.29) |
| keycloak 26.8.4 | 0 | 1 | 1 HIGH open, reason given (no fixed version; newest patch per D175) |
| fuseki 6.4.0 | 21 | 51 | open, reasons given (bundled silk-arq jar never invoked; no upgrade path; no host port per D83/D107); accepted per D175 |
| backend image | 0 | 2 | 2 HIGH open, reasons given (base image, no reachable fix) |
| proxy image | 0 | 9 | 9 HIGH open, reasons given (busybox in the Alpine base) |
| ui image | 0 | 9 | 9 HIGH open, same reasons |

The counts match the build's own scan. The build fixed the one dependency CRITICAL and lists every remaining finding with a reason; the shortfall against Q5 for the own images is recorded in DEVIATIONS.md. Semgrep: 4 findings (1 ERROR: no `USER` in backend/Dockerfile, so the container runs as root; 3 WARNINGs: `$http_host` use in the nginx configs), 0 new since before the fix round. gitleaks not run, Opengrep not run. SonarQube did not come up within 420 s, so Sonar was not run. Stub lint and outbound checks: 0 errors, 0 warnings.

## 6. Technology stack, stability, acceptance, regressions

### Technology stack

`report/stack.md` (check_stack.py): **"No `technology_stack` in build.yaml or project.yaml: not checked."** The automated check did not run because project.yaml carries no `technology_stack` key. `acceptance.md` lists the stack check as **observed, not measured, not blocking**. No decision allows or forbids this. For the record, the RUN.json build profile names the stack (Java 21, Spring Boot 4.x, Fuseki dataset `vocabulary`, Keycloak realm `simpl`, Vue 3 + Vite + TypeScript + PrimeVue unstyled + TailwindCSS, nginx) and the build's own REUSE.md names matching versions (Spring Boot 4.1.2, Fuseki 6.4.0, Keycloak 26.8.4, Vue 3.5.48, Vite 6.4.6, PrimeVue 4.5.5, Tailwind 3.4.19). I did not independently verify those versions against the running images.

### Stability

`verification.md` names **no unstable scenario**: "Unstable scenarios (result changed in the second run): 0, counted as failed". I compared the two post-fix result sets (`reports/rerun/` against `reports/`) scenario by scenario: all 329 outcomes are identical. There is nothing to attribute to test or build.

### Acceptance

The verdict of `acceptance.md` as it stands: **NOT GOOD ENOUGH**, made by the factory alone (no hand fix recorded). It has no "cannot verify" line, so there is nothing to repeat. Its table:

| Check | Blocking | Result | Detail |
|---|---|---|---|
| regressions | yes | met | 0 of 0 regression scenarios passed |
| server_errors | yes | NOT MET | 10 server errors, 28 other fuzz findings |
| criteria | yes | met | 84 criteria pass all their scenarios, 1 does not, of 85 live (98.8%, minimum 90%); 0 live criteria have no scenario |
| stack | observed | not measured | no technology_stack in project.yaml |
| coverage | observed | not measured | no quality.line_coverage_min |
| interfaces | observed | not measured | no WireMock mappings, no neighbour contract |
| size | observed | not measured | 6045 own lines, 85 criteria, 71.1 lines per criterion, no target |
| runtime_errors | observed | NOT MET | 198 different errors (1365 log lines) and 2 repeated warnings |
| unstable | observed | met | 0 unstable scenarios |
| security | observed | met | Semgrep 4 (ERROR 1, WARNING 3); 0 new since the start of the cycle |

The Definition of Done items "every acceptance criterion met" and "fuzzing causes no server error" are NOT MET; the rest are met, not checked, or to confirm by a person. Next step per acceptance.md: fix the blocking checks as a patch on this build, at most 2 patch rounds.

### Known issues, sorted

1. **Spec gap**: the 64-parts scenario (D169 vs D121, section 3.1.1). Owner question R-223.
2. **Test bug**: the `@1.3` Close example (section 3.1.2). D209 names no Close button; D177 forbids testing unfixed wording.
3. **Build bug, low severity**: keyboard operability of the status dialog via the row actions menu (section 3.1.3). The declared ARIA menu pattern has no arrow-key support.
4. **Build bug, high severity**: malformed `Accept: ;` returns 500 on 8 operations (section 3.3). Right behaviour: 406 per D63, never 5xx. This is why the blocking check `server_errors` fails.
5. **Build bug, high severity**: unhandled 500 on POST /vocabularies/searches and PATCH /vocabularies/{name} (section 3.3). Right behaviour: a decided 4xx problem response.
6. **Build bug, medium severity**: Q1 p95 missed under the throughput load on GET /vocabularies (510 ms) and POST /vocabularies/searches (930 ms) against the 300 ms target.
7. **Test bug (harness)**: the suite's `load/locustfile.py` crashed the large profile (`TypeError: 'int' object is not callable` on `self.user.wait_time()`; the file defines `wait_time` as a method in one user class and as an int class attribute in another). No `load.json` was written. Not a build bug.
8. **Environment**: 20 HIGH in the own images (base images, no reachable fix, sandbox forbids package upgrades inside Dockerfiles), accepted with reasons; fuseki 21 CRITICAL + 51 HIGH and keycloak 1 HIGH are third-party, accepted per D175.
9. **Environment**: the Keycloak deprecation warning on every token request (E1 test client configuration).
10. **Build bug, low severity**: 401 and 403 rejections write no log line (OWT-A09 partly met; THREATS.md overstates the logging evidence).
11. **Build bug, low severity (process)**: D206 not implemented (operation table and proxy Allow maps hand maintained, no derivation or disagreement test) and not recorded in DEVIATIONS.md.
12. **Document bugs**: REUSE.md's false `stop_grace_period` claim and missing D93 rows; QUALITY.md missing the D191 availability sentence; BUILD-LOG.md:21 contradicting the one-replica default; TRACEABILITY.md's Q5 row citing JaCoCo 98.11% where QUALITY.md and FIX-ROUND.md say 97.8%.
13. **Unknown**: the single proxy 5xx during the api window (section 3.4).

### Regressions

Regression scenarios: **0 passed, 0 failed, 0 not run, of 0**. The register is empty (the input has no regression register, per COVERAGE.md). No REG id failed. No REG id is without a scenario.

Candidate regressions (build bugs of section 3 not yet in the register), each with the failing check and the right behaviour:

- **Malformed Accept 500**: failing check fuzz ST121 on for example GET /health and GET /vocabularies/{name}. Right behaviour: 406 problem+json per D63 (or 400), never 500.
- **Unhandled 500 on searches and PATCH**: failing check fuzz ST101 on POST /vocabularies/searches and PATCH /vocabularies/{name}. Right behaviour: a decided 4xx problem response per D51/D52.
- **Keyboard dialog flow**: failing scenario `The status dialog is operable by keyboard` (status_access_external_ui.feature:91). Right behaviour: the dialog opens from the keyboard flow and focuses Cancel (D209, Q6).
- **Q1 p95 under load**: failing measurement on GET /vocabularies and POST /vocabularies/searches in `load-throughput.json`. Right behaviour: p95 ≤ 300 ms at the offered load.
- The 64-parts scenario becomes a candidate regression only if the owner answers R-223 that empty-name parts count toward the limit.

## 7. New spec gaps

Questions for the owners that steps 20 to 30 did not raise. The highest R id referenced by the input decisions is R-222, so these are proposed as R-223 onward.

1. **R-223**: Do multipart parts with an empty name count toward the 64-part limit of D169, given D121 says the container ignores them and the request is judged without them? (Raised by limits.feature:124.)
2. **R-224**: What control "closes the dialog" of D209 (a Close button, the backdrop, Escape), and may a test rely on its accessible name, given D177 leaves unfixed texts free?
3. **R-225**: Which keyboard interaction must the row actions menu support for D209's "reachable by keyboard": arrow keys per the ARIA menu pattern, or Tab?
4. **R-226**: What must a syntactically malformed Accept header (for example `Accept: ;`) answer: 406 per D63, or 400? D63 lists accepted values but does not cover a malformed header.
5. **R-227**: What are the decided thresholds for 414 (request target) and 431 (request head)? The build chose 8192 bytes; no decision fixes a number (recorded as an assumption in BUILD-LOG.md and DEVIATIONS.md).
6. **R-228**: Who may read GET /v1/openapi.yaml? The build made it public like /v1/health; no decision says.
7. **R-229**: Where do 503 declarations belong in the published contract for secured operations that depend on the store? The contract declares 503 only for /health (70c finding on SOA-05).
8. **R-230**: What exact availability statement must QUALITY.md carry for D191, as a deliverable check (70c finding 4)?
9. **R-231**: May a shipped image carry default store credentials (application.yaml bakes `read-secret`/`update-secret`) against D83's environment requirement (70c finding 5, MACH-07 partly)?
10. **R-232**: Does the Q1 p95 target of 300 ms apply per operation at the D99 throughput shape? The load test shows two operations above it while all others meet it.

## 8. Compared with earlier runs

RUN.json names the earlier runs. Their case counts use a different counting basis (cases including outline examples) than this run's 329 scenarios, so the percentages are not directly comparable.

| Run | Result (as recorded in RUN.json) | Notes |
|---|---|---|
| run13 (21 Nov 2026) | 551 of 552 cases | Q1 missed once (list p95 347 ms), axe 0 violations, 1 build bug (D76 multipart, now D169) |
| run12 (20 Nov 2026) | 466 of 470 cases | Q1 met (list p95 280 ms), 2 build bugs (D158, D52/D76), 1 test bug |
| run11 (20 Nov 2026) | 547 of 549 cases | Q1 met, 1 build bug (D18) |
| run10 (20 Nov 2026) | 527 of 530 cases | two backends, 3 build bugs |
| run9 (19 Nov 2026) | 476 of 479 cases | Q1 met at the D99 load, 2 UI failures (D100, D101) |
| run8, run7, run6, run5, run4, run1 | 463/465, 420/424, 428/432, 463/468, 379/386, 74/74 + 22/22 | earlier history |
| **visteps1 (this run)** | **319 passed, 3 failed, 7 not run, of 329 scenarios** | acceptance NOT GOOD ENOUGH; axe 0 violations; fix round repaired 40 of 43 first-run failures |

Points of comparison. The Q1 list p95 problem from run13 (347 ms) repeats here, worse: GET /vocabularies p95 510 ms and POST /vocabularies/searches p95 930 ms at the throughput load. axe is again 0 violations, consistent with run9 to run13. The earlier runs' known build bugs (D76/D169 multipart, D158, D52, D18, D121, D100, D101, D90, D99, D71) do not fail here; D169 still has one open reading question (R-223). New in this run: the fuzz server errors (malformed Accept, two unhandled 500 paths), which no earlier run's report mentions, and the D209 keyboard dialog failure.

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
- Machine, this run: 3.1 h of step time, agent cost 0.23 USD (plus Ollama Cloud tokens, billed by Ollama)
- Baseline without the factory: none in build.yaml (effort_baseline), so no ratio
- Note: nobody logged hours for this component; the people lines read 0 for that reason, not because nobody worked
