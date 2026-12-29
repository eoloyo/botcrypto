# Final report: Simpl-Open vocabulary-manager, run simpl-open-vocabulary-manager-visteps1 (final state after fix round 2, 29 December 2026)

## 1. In short

The run built the vocabulary-manager component from the Simpl-Open specs: a Java 21 Spring Boot 4.1.2 backend, an Apache Jena Fuseki 6.4.0 store (E3), Keycloak 26.8.4 for identity (E1), a Vue 3 + Vite + TypeScript UI with PrimeVue (unstyled) and TailwindCSS (E6, D167), and an nginx proxy. Own code is 6161 lines in 64 files (report/size.md). The build covers 85 live acceptance criteria and 224 decisions.

The final suite score is **321 passed, 1 failed, 7 not run, of 329 scenarios**. 84 of the 85 live criteria have all their scenarios passing; 1 does not (SIMPL-18162/AC4, whose only scenario is `@wip` and did not run). The acceptance verdict is **NOT GOOD ENOUGH**: the blocking check `server_errors` is not met because fuzzing still produces 1 server error and 23 other findings, and the observed `runtime_errors` check is not met.

Two fix rounds ran. Round 1 (28 December) took the first suite run from 279 passed, 43 failed, 7 not run, of 329 down to 319 passed, 3 failed, 7 not run. Round 2 (29 December) fixed 2 of the remaining 3 failures (both UI dialog scenarios) and most of the engine findings: the fuzz server errors went from 10 to 1, the compaction space leak was fixed, and the Q1 load miss was fixed (all p95 targets now met in the step 70 load). Round 2 left 1 failure, the 64-parts scenario, which the code writer declares not a build bug but which still fails. No fix broke a scenario that passed before.

What this means: the build is close to the bar. The remaining blockers are one unhandled 500 on POST /vocabularies/searches that no test caught, and one genuinely ambiguous decision pair (D169 against D121) that only the spec owners can settle.

Suite provenance: the tests were taken over unchanged from run msds1 plus 3 extra scenarios (RUN.json suite seal, `bp02b_extra.feature`). There is no `tests/review/SUITE-REVIEW.md` in this run and the msds1 directory is now empty, so the step 45 review and the test writer's answers are not available to this report. The test writer's own findings travel in `tests/work/COVERAGE.md`; where they matter below I cite that file.

## 2. Results

Total: **321 passed, 1 failed, 7 not run, of 329 scenarios** (basis: `reports/api.json` + `reports/ui.json`, the post-round-2 runs, as counted by `report/verification.md`; I recomputed the same numbers from the result files).

### Per feature

| Feature | Passed | Failed | Not run | Total |
|---|---|---|---|---|
| Create a vocabulary through the API | 13 | 0 | 0 | 13 |
| Create and change vocabulary versions | 22 | 0 | 0 | 22 |
| Enforce decided request and upload limits | 23 | 1 | 0 | 24 |
| Query vocabulary metadata, history, content and search results | 52 | 0 | 1 | 53 |
| Register, search, download and remove external vocabularies | 33 | 0 | 0 | 33 |
| Respond when the vocabulary store is unavailable | 0 | 0 | 6 | 6 |
| Secure every operation and preserve the HTTP contract | 91 | 0 | 0 | 91 |
| Status changes, access control and external vocabularies in the UI | 16 | 0 | 0 | 16 |
| Tests of the BP02B step files that the locked suite did not have | 3 | 0 | 0 | 3 |
| Validate vocabulary content and references during creation | 33 | 0 | 0 | 33 |
| Vocabulary creation, update and validation in the UI | 21 | 0 | 0 | 21 |
| Vocabulary list, details and downloads in the UI | 14 | 0 | 0 | 14 |

The 6 store-down scenarios count as not run on this basis because the verification reads only the api and ui result files. They ran in the dedicated store-down step and all 6 passed (`reports/store-down.json`: 6 passed, 0 failed, 0 not run, of 6). The 1 not-run query scenario is `An internal list error returns 500 with problem details` (SIMPL-18162/AC4, tagged `@wip` per D179: no 500 fault injection exists).

### Per tag kind

Computed from the final result files; a scenario is counted once in each kind it carries. The `ui` and `MACH-04` tags sit at feature level on the three UI features (51 scenarios).

| Tag kind | Passed | Failed | Not run | Total |
|---|---|---|---|---|
| criterion (SIMPL-*, AC_SIMPL-*) | 127 | 0 | 1 | 128 |
| decision (D*, E*) | 321 | 1 | 7 | 329 |
| quality (Q1 to Q6) | 53 | 1 | 0 | 54 |
| rule (API-*, BLG-*, DDD-*, MACH-*, NFR-*, OWA-*, SEC-*), scenario level | 222 | 1 | 6 | 229 |
| negative | 209 | 1 | 7 | 217 |
| ui (feature level) | 51 | 0 | 0 | 51 |
| a11y | 6 | 0 | 0 | 6 |
| wip | 0 | 0 | 1 | 1 |
| store-down | 0 | 0 | 6 | 6 |
| regression | 0 | 0 | 0 | 0 |

Every scenario carries at least one decision tag, so the decision row equals the total. Suite-time counts in `COVERAGE.md` (criterion 126, decision 326, quality 54, rule 269, negative 216, ui 51, wip 1, store-down 6) differ slightly because of tag classification at feature level. For rule-level detail, `verification.md` lists 20 rules tested; the only rule failures are BLG-err-problem (194 scenarios, 188 passed, 1 failed, 5 not run) and NFR-04 (43 scenarios, 42 passed, 1 failed), both from the single failing scenario. MACH-04 passes fully (51 passed, 0 failed, of 51).

### Criteria

85 live criteria. 85 have a scenario (100%). 84 have all their scenarios passing; 1 does not, out of 85. The one is **SIMPL-18162/AC4**: its only scenario is `@wip` per D179 and did not run. No criterion has a failed scenario.

### Decisions

224 decisions. 167 have a scenario (75%). 157 have all their scenarios passing; 67 do not, out of 224. Three have a failed scenario, all the same scenario: **D52** (12 scenarios, 11 passed, 1 failed), **D169** (8 scenarios, 7 passed, 1 failed), **Q2** (44 scenarios, 43 passed, 1 failed). Seven more differ only by not-run scenarios (the store-down and wip scenarios): D17, D44, D48, D103, D134, D162, D179. 57 decisions have no scenario at all, mostly scope, document, deployment and measurement decisions (for example D2, D45, D61, E3, E6, Q3, Q4, Q5, D83, D87, D99, D131, D152, D185).

## 3. Failures

### 3.1 The one failing scenario

**`More than 64 parts returns one body issue before unknown-field checks`** (limits.feature:124, tags D52, D169, Q2, NFR-04, negative, BLG-err-problem). The scenario sends 65 multipart parts: 4 named fields (one of them `unknown`), 60 parts with an empty name and 1 file. Expected per the suite's reading of D169: 400 with one issue in `body` named `body`, before the unknown-field check. Actual: 400 with one issue named `unknown` (the unknown-field issue of D52).

Cause: **spec gap**. D169 says "More than 64 parts gives 400 with one issue in: body, name: body, checked before the unknown-field check". D121 says a part with an empty name is ignored by the container and "the request is judged without it", and forbids an own multipart parser. Tomcat drops the empty-name parts, so the build counts 5 parts and answers the unknown-field issue, which is correct under D121 + D52 and wrong under the suite's reading of D169. The two decisions do not say whether ignored parts count toward the 64. The owner question is R-223 (section 7). The test writer kept the scenario (it is listed under D52, D169 and Q2 in `COVERAGE.md` without flagging the conflict); no step 45 review document exists in this run to confirm what was flagged there. The round-2 code writer answered that this is "not a build bug" and verified six request variants live, but the scenario still fails with the same message in both post-round-2 runs, so that answer does not settle the question for the suite.

### 3.2 The fix rounds

Round 1 (28 December, after the first suite run): the first run had **279 passed, 43 failed, 7 not run, of 329** (per the earlier report of this run; the round-1 before-fix reports were later overwritten). Round 1 fixed 40 of the 43 and left 3.

Round 2 (29 December, `repair2.py`, `failed_before: 3`): the before state, verified directly from `tests/work/reports/before-fix/`, was **319 passed, 3 failed, 7 not run, of 329**. The after state is **321 passed, 1 failed, 7 not run, of 329**.

- Fixed: **2 of the 3** remaining failures. `Cancelling a status dialog sends no request -- @1.3` and `The status dialog is operable by keyboard` (both status_access_external_ui.feature, tags D209, Q6, NFR-10, MACH-04) now pass. The build added a header button named exactly `Close` that dismisses the dialog with no request (D209 lists closing the dialog as a dismiss way; D177 leaves its name free), and implemented the WAI-ARIA menu button keyboard model in the row actions menu (arrow keys with wrap-around, Home, End, Escape).
- Left: **1 of the 3**, the 64-parts scenario of section 3.1. The code writer's reason is the D121 reading (empty-name parts are judged without); the scenario still fails, so the reason is an interpretation, not a fix.
- Did a fix break a scenario that passed before: **no**. I compared the before-fix and final result files scenario by scenario: the only transitions are the two failed to passed above. No scenario that passed before round 2 fails after it, and the 7 not-run scenarios are the same 7.

Round 2 also treated the engine findings from `FIX-ROUND.md`: the 10 random-request 500s were fixed down to 1 remaining (section 3.3); the compaction script leak was fixed (`deleteOld=true`, proven 416 MB to 340 MB with one dataset generation before and after); the Q1 miss was fixed (section 5); the Trivy findings were left with reasons (section 5). The code writer's claim of "zero 5xx in 569 fuzz requests" does not hold for the step 70 fuzz run, which still found one 500 on POST /vocabularies/searches.

### 3.3 Fuzz findings

Schemathesis against `specs/api/vocabulary_openapi-tier1.yaml`, 20 operations, 30 examples each, seed 1: 26 failed checks, 3 explained by a decision (D9 twice, D19), **23 findings, 1 of them a server error** (`report/fuzz-summary.md`, `report/fuzz.json`). The detail strings in both files are truncated by the pipeline (for example `The path value '9223`, `The field 'descripti`), so the exact fuzz inputs were only partly read.

- **Build bug, high severity: 1 server error.** POST /vocabularies/searches, check ST101, status 500, "Internal Server Error". The runtime log confirms 13 `GlobalExceptionHandler: Unhandled error on POST /v1/vocabularies/searches` lines during fuzz. A client input must never give a 5xx; D51 and D52 decide a 4xx problem answer for every bad input. No suite scenario catches this. Candidate regression (section 6). The triggering input is not visible in the truncated fuzz detail.
- **Contract problem in the OpenAPI: 8 findings, undocumented 401** (ST103 on POST /external-vocabularies, POST /vocabularies, POST /vocabularies/{name}/versions, GET /content/{name}, GET /content/{name}/versions/{version}, and 3 stateful). The published contract does not declare 401 on those operations. The behaviour itself is decided by D17 (401 before other checks) and is listed in the build's `fuzz-known.yaml` under D17, so the build side is covered; the finding is the contract lag recorded under D39 and D79. Not a build bug.
- **Decision the fuzz list has but the step did not attribute: 3 findings, 413 on oversized multipart requests** (ST201 on POST /vocabularies, POST /vocabularies/{name}/versions, stateful). The fuzz request was both schema-violating and over 6 MB. D51 and D169 decide size before shape: a whole request over 6 MB gets 413 with no issues, whatever its parts. Listed in `fuzz-known.yaml` under D15 and D76. Not a build bug.
- **Decision the fuzz list has: 2 findings, unknown fields rejected with 400** (ST202 on POST /external-vocabularies/content, field `ÅÜ...`; PATCH /vocabularies/{name}, field ``). D52 decides 400 for unknown fields even where the schema does not say `additionalProperties: false`; listed in `fuzz-known.yaml` under D21, D52, D70, D121. The published contract allows these properties; that contract lag is recorded per D39 and D79. Not a build bug.
- **Decision the fuzz list misses, and a reading gap by the build: 6 findings, integer and path values outside int32 rejected with 400** (ST202 with `9223372036854775807`-style values on GET /external-vocabularies, GET /vocabularies/{name}/versions, GET /content/{name}/versions/{version}, GET /vocabularies/{name}/versions/{version}, PATCH /vocabularies/{name}/versions/{version}, and `The version must be` on POST /vocabularies/searches). D91 decides every integer is int32 and D49 decides invalid path values give 400. D49 is listed in `fuzz-known.yaml`; **D91 is not**, although D203 says explicitly "fuzz-known lists D91 for integers in JSON bodies too". The build had D91 and D203 as inputs, so this is a reading gap by the build, not a spec gap. The published contract types these values as int64, which is the contract problem recorded per D39, D79 and D203.
- **Decision the fuzz list has: 1 finding, pageSize above 100 rejected with 400** (ST202 on GET /vocabularies, value `262425974...`). D22 caps pageSize at 100; listed in `fuzz-known.yaml` under D22. The contract states no maximum. Not a build bug.
- **Decision the fuzz list has: 1 finding, field rule on POST /vocabularies/{name}/versions** (ST202, detail truncated to `The field 'descripti`). Most likely a description outside 1 to 1000 characters, decided by D37 and listed in `fuzz-known.yaml` under D37. Detail only partly read.
- **Decision the fuzz list has: 1 finding, stateful search array** (ST202, detail truncated to `The array 'namespace`). Search array outside the decided sizes, decided by D38 and listed in `fuzz-known.yaml` under D38. Detail only partly read.

The 3 checks the step did attribute are correct: POST /external-vocabularies and POST /vocabularies ST202 are the D9 case (the OpenAPI types the file as binary; the decisions require valid Turtle), and GET /vocabularies ST201 is the D19 case (the name filter pattern is relaxed to `^[A-Za-z0-9]+$`). The D9 pair is itself a contract problem in the OpenAPI that the step attributed correctly.

Compared with the pre-round-2 fuzz (10 server errors, 28 findings): the 8 malformed-`Accept` 500s (ST121) and the PATCH 500 are gone; the round-2 fixes for the header split in `RequestPipelineFilter` and for `readStatus` on array or object statuses hold. One unhandled 500 path on POST /vocabularies/searches remains.

### 3.4 Runtime errors

`report/runtime-errors.md` summarises 68581 service log lines from the api, ui and fuzz windows into 215 different errors (1479 lines) and 2 repeated warnings. I read that summary, not the raw logs; the log was only partly read. One line per error family and per repeated warning:

- **riot Turtle parse errors, about 200 distinct messages, roughly 1400 lines, almost all during fuzz, 3 during api**: caused by the tests on purpose. The fuzzer sends invalid Turtle as file content, which the build rightly answers 400 per D9. The 3 api lines (2 `Undefined prefix`, 1 `Out of place: [KEYWORD:this]`) come from the negative validation scenarios that upload `fixtures/invalid.ttl`. Not a build bug; the volume is Jena RIOT logging rejected input at error level.
- **`GlobalExceptionHandler: Unhandled error on POST /v1/vocabularies/searches`, 13 times, during fuzz**: build bug that no test caught (the fuzz ST101 of section 3.3). Candidate regression.
- **proxy 5xx access lines, 14 (13 during fuzz, 1 during api)**: the 13 fuzz lines are the searches 500 above. The single api line is **unknown**: no api scenario failed and none expects a real 500 (the `@wip` 500 scenario did not run); the raw proxy log was not read line by line.
- **Warning: riot `Unicode replacement character U+FFFD in prefixed name`, 587 times, during fuzz**: caused by the fuzz on purpose (invalid input).
- **Warning: Keycloak `full-scope-allowed ... deprecated client switch`, 389 times (265 api, 124 ui)**: environment. The E1 test clients carry the deprecated switch and every token request logs it. Not a build bug.

The pre-round-2 error families that are gone: the PATCH unhandled error and the `dispatcherServlet threw exception` lines no longer appear.

## 4. Traceability

Per `report/verification.md` and the build's `TRACEABILITY.md`:

- Live criteria with a passing scenario: **84, 1 without, of 85** (98.8%). The one without is SIMPL-18162/AC4 (only scenario `@wip` per D179, not run).
- Live criteria with a scenario at all: **85, 0 without, of 85** (100%).
- Live criteria with code according to the build's `TRACEABILITY.md`: **85, 0 without, of 85**. Every story row names backend code, UI code where applicable, and tests. This is the build's own claim; I did not verify each row against the code. The 70c review found record-keeping slips but no criterion without code.
- Criteria with nothing (no scenario, no code): **none**.
- Decisions with a scenario: 167, 57 without, of 224. The 57 are mostly scope, document, deployment and measurement decisions.

## 5. Quality of the build

### Quality targets (Q decisions)

| Target | Target value | Measured value | Verdict |
|---|---|---|---|
| Q1 performance | reads p95 at most 300 ms; create or new version p95 at most 3 s up to 1 MB and at most 30 s at 5 MB (D71); 20 reads/s + 1 write/s sustained | Step 70 load after round 2 (`reports/load-throughput.json`, 20 users, 300 s, offered 20 reads/s + 1 write/s): achieved 19.93 reads/s and 0.999 writes/s, 0 errors, every operation under target (GET /vocabularies p95 260 ms, POST /vocabularies/searches p95 97 ms, writes p95 120 ms against 3000 ms). Before the round-2 fix the same profile measured GET /vocabularies p95 510 ms and searches p95 930 ms (missed). Large profile (`reports/load-large.json`): crashed on the suite's own locustfile bug; 1 request completed (POST /vocabularies/{name}/versions at 5 MB, p95 9532 ms, within the 30 s target); the 5 MB create never ran; `run.sh` exited 1 and wrote no `reports/load.json`. Build's own measurements (QUALITY.md): create 1 MB p95 1.1 s, 5 MB 10.0 s, download 2 MB 0.33 s | Met on the throughput profile. The 5 MB create leg is unmeasured because of a test harness bug, not a build bug |
| Q2 limits | every limit of D15, D22, D37, D38, D56, D71, D76, D169 with its decided error | 44 scenarios tagged Q2: 43 passed, 1 failed, 0 not run (the 64-parts scenario, spec gap D169 versus D121) | Not met (1 failing scenario) |
| Q3 availability, backup, restore | RTO 30 min, RPO 24 h; backup, restore, compaction | Not measured in step 70 (operational; D191 says availability is not measured in a factory build). The build tested backup, restore and compaction live (QUALITY.md Q3: 627-triple round trip, refusal path tested, compaction 416 MB to 340 MB). 70c verdict on NFR-06: met | Not measured, reason recorded |
| Q4 design load | 20 concurrent users, 1000 vocabularies with 20 versions each (D99), files to 5 MB | The step 70 throughput profile ran at 20 concurrent users for 300 s with all operation targets met; the report files do not record whether the full D99 seed was in place. The build's own repair-round measurement at the full D99 seed: GET /vocabularies p95 133 ms, searches p95 97 ms, 20.0 of 20 reads/s sustained (BUILD-LOG.md, repair round item 4) | Partly measured |
| Q5 coverage and scans | coverage gates; no HIGH or CRITICAL in own images and dependencies | JaCoCo 97.6% line (2617 of 2680) and 93.5% branch (1138 of 1217) against the 80/60 gates, 378 backend tests green (`mvn clean verify`), per QUALITY.md and FIX-ROUND.md. The engine coverage check did not run (no `quality.line_coverage_min`; `report/coverage.md`). Trivy: deps 0 HIGH, 0 CRITICAL; own images 20 HIGH, 0 CRITICAL, accepted with reasons, shortfall against Q5 recorded in DEVIATIONS.md; fuseki 21 CRITICAL + 51 HIGH and keycloak 1 HIGH third-party, accepted per D175 and REUSE-08 with a reachability analysis | Partly met (coverage gates met per the build; 20 HIGH in own images is a recorded shortfall) |
| Q6 accessibility | WCAG 2.1 AA | axe: 0 violations on 6 pages (`reports/axe.json`). Q6 scenarios: 10 passed, 0 failed, 0 not run, of 10 (`verification.md`) | Met |

NFR-13 (every NFR with a target has a test or measurement in step 70, or is listed as not measured with the reason): 70c verdict **met**. Caveats: the step 70 load wrote no `load.json`, so the Q1 and Q4 measurements are partial; 70c notes the measurement scripts were kept in /tmp, not in the repo.

Mutation score: not measured anywhere in this run.

### Reuse

`REUSE.md` is present with 19 capability rows and 9 pattern rows. The 70c verdicts on the REUSE rules: **REUSE-01 met** (Keycloak + keycloak-js with PKCE, Nimbus JOSE), **REUSE-02 met** (Jena RIOT, Jackson, n3 in the browser; no hand parsers), **REUSE-03 met** (Fuseki, Keycloak, nginx are configured products), **REUSE-04 met** (OpenAPI, OIDC bearer, JSON, RFC 9457 problem+json), **REUSE-05 partly** (the catalogue lines http-client and participant-shared-code are not addressed at all), **REUSE-06 met** (named patterns table matches the code), **REUSE-07 met** (one row per capability with product, version and reason), **REUSE-09 met** (no vendored or patched library code; the Tomcat override is a managed version property).

### Main 70c findings and disagreements

The final design review (`report/design-review.md`, 29 December, after round 2) reviewed 160 rules with `check: review`. MUST: 56 rules, 41 met, 10 partly, 1 not met (CODE-11, recorded as deviation D135), 4 not applicable. SHOULD: 104 rules, 67 met, 10 partly, 12 not met, 15 not applicable. Five most important findings:

1. **SEC-X01 is not mentioned in DEVIATIONS.md**: the store credentials fall back to hard coded constants in `application.yaml:33-36` (`read-secret`, `update-secret`); a missing outgoing credential does not stop the component at start up.
2. **Access denied events (401, 403) and administrative changes produce no log line**, only counters. OWT-A09 and OWASP-10 are only partly met, and neither is in DEVIATIONS.md.
3. **No TLS inside the stack and no encryption at rest**; the deferral to the platform is recorded (D185), so OWT-A04, ARCH-17 and ARCH-19 stay partly.
4. **REUSE.md and QUALITY.md claim a compose `stop_grace_period`, but `compose.yaml` has no such key**; graceful shutdown comes from the application only.
5. **No logical or physical data model as diagrams**; the store layout lives in prose, so the DATA LDM and PDM rules fail (DATA-03, DATA-17, DATA-20, DATA-22 to DATA-25 not met).

Also noted by 70c: the backend container runs as root (ARCH-30 partly; this is the Semgrep ERROR). Disagreements with the build's own documents: SEC-X01 unreported; OWT-A09 and OWASP-10 implied met while the code has no log lines; the two untrue `stop_grace_period` claims; REUSE.md missing the two catalogue lines; README says 370 tests where QUALITY.md says 378. I add one inconsistency 70c did not list: BUILD-LOG.md's assumptions still say the stack runs two backend replicas by default, while fix round 1 item 6 and the delivered compose default one instance.

### Own tests, coverage, deviations

Backend: `mvn clean verify` green, 378 tests, JaCoCo gates 80/60 met (97.6% line, 93.5% branch per QUALITY.md and FIX-ROUND.md). UI: 124 Vitest tests in 17 files, ESLint and Prettier green. The engine's own coverage check did not run (no `quality.line_coverage_min` in build.yaml or project.yaml). Mutation score not measured.

Deviations from the rules, with rule ids, all recorded in DEVIATIONS.md unless noted: **API-46** (problem type split, decided by D48), **CODE-21, CODE-52, SEC-11** (Simpl log format and ELK shipping, D105), **CODE-11** (interfaces for single implementations, D135), **OWT-A07 part** (failed-token limiting deferred to the gateway, D164), the **D185 platform MUST rules** (TLS in transit, encryption at rest, alerting), **D83 part** (store users can start compaction, D193), **Q5** (20 HIGH in own images), **Q5 with D175** (fuseki image 21 CRITICAL + 51 HIGH, accepted per REUSE-08 with the reachability analysis in SECURITY-SCAN.md section 3.4), **D94 trace part** (own filter instead of Micrometer Tracing), **D166** (`allowTrace=true`), **D158/D178 residual** (inputs beyond the raised proxy and connector limits still get the server's default HTML answer). Found by 70c but not recorded in DEVIATIONS.md: **SEC-X01** (credential fallbacks) and the **OWT-A09 / OWASP-10** logging gap.

### Scans

HIGH and CRITICAL per target from `scan-summary.md` (independent Trivy run, 2026-12-29T10:25), set against the build's `SECURITY-SCAN.md`:

| Target | CRITICAL | HIGH | Build's SECURITY-SCAN.md |
|---|---|---|---|
| deps | 0 | 0 | 0/0 after fixing the one CRITICAL (Tomcat CVE-2026-118028, overridden to 11.0.29) |
| keycloak 26.8.4 | 0 | 1 | 1 HIGH open, reason given (no fixed version; newest patch per D175) |
| fuseki 6.4.0 | 21 | 51 | open, reasons given (bundled Silk jar never loaded, shadowed by fuseki-server.jar; no upgrade path; REUSE-09 forbids patching; no host port per D83/D107); accepted per D175 and REUSE-08 |
| backend image | 0 | 2 | 2 HIGH open, reasons given (pinned base image, no reachable fix, sandbox forbids package installs in Dockerfiles) |
| proxy image | 0 | 9 | 9 HIGH open, same reasons (busybox in the Alpine base) |
| ui image | 0 | 9 | 9 HIGH open, same reasons |

The counts match the build's own scan exactly. The build fixed the one dependency CRITICAL and lists every remaining finding with a reason; the shortfall against Q5 for the own images is recorded in DEVIATIONS.md. Semgrep: 4 findings (ERROR 1: no `USER` in backend/Dockerfile, so the container runs as root; WARNING 3), 0 new since the start of the cycle. gitleaks not run, Opengrep not run. SonarQube did not come up within 420 s, so Sonar was not run. Stub lint and outbound checks: 0 errors, 0 warnings.

## 6. Technology stack, stability, acceptance, regressions

### Technology stack

`report/stack.md` (check_stack.py): **"No `technology_stack` in build.yaml or project.yaml: not checked."** The automated check did not run because neither file carries a `technology_stack` key. `acceptance.md` lists the stack check as **observed, not measured, not blocking**, so no mismatch blocks. No decision allows or forbids a deviation. For the record, the RUN.json build profile names the stack (Java 21, Spring Boot 4.x, Fuseki dataset `vocabulary` per E3, Keycloak realm `simpl` per E1, Vue 3 + Vite + TypeScript + PrimeVue unstyled + TailwindCSS per E6 and D167, nginx proxy) and the build's REUSE.md names matching versions (Spring Boot 4.1.2, Fuseki 6.4.0, Keycloak 26.8.4, Vue 3.5.48, Vite 6.4.6, PrimeVue 4.5.5, Tailwind 3.4.19). I did not independently verify those versions against the running images.

### Stability

`verification.md` names **no unstable scenario**: "Unstable scenarios (result changed in the second run): 0, counted as failed". I compared the final and rerun result sets (`reports/` against `reports/rerun/`) scenario by scenario: all 329 outcomes are identical (321 passed, 1 failed, 7 not run in both). There is nothing to attribute to test or build.

### Acceptance

The verdict of `acceptance.md` as it stands: **NOT GOOD ENOUGH**, made by the factory alone (no hand fix recorded). It has no "cannot verify" line, so there is nothing to repeat. Its table:

| Check | Blocking | Result | Detail |
|---|---|---|---|
| regressions | yes | met | 0 of 0 regression scenarios passed |
| server_errors | yes | NOT MET | 1 server errors, 23 other fuzz findings |
| criteria | yes | met | 84 of 85 live criteria with a scenario pass all their scenarios (98.8%, minimum 90%); 0 live criteria have no scenario |
| stack | observed | not measured | no technology_stack in project.yaml |
| coverage | observed | not measured | no quality.line_coverage_min |
| interfaces | observed | not measured | no WireMock mappings, no neighbour contract in the input |
| size | observed | not measured | 6161 own lines, 85 criteria, 72.5 lines per criterion, no target |
| runtime_errors | observed | NOT MET | 215 different errors (1479 log lines) and 2 repeated warnings |
| unstable | observed | met | 0 unstable scenarios |
| security | observed | met | Semgrep 4 (ERROR 1, WARNING 3); gitleaks not run; Opengrep not run; 0 new since the start of the cycle |

The Definition of Done items "every acceptance criterion of the story is met" and "fuzzing the API causes no server error" are NOT MET; the rest are met, not checked, or to confirm by a person. Next step per acceptance.md: fix the blocking checks as a patch on this build, at most 2 patch rounds per cycle; after that a person decides.

### Known issues, sorted

1. **Spec gap**: the 64-parts scenario (D169 versus D121, section 3.1). Owner question R-223. Not a build bug on either reading; the owners must settle which reading is right.
2. **Build bug, high severity**: unhandled 500 on POST /vocabularies/searches (fuzz ST101; 13 log lines during fuzz). Right behaviour: a decided 4xx problem response per D51 and D52, never 5xx. This is why the blocking check `server_errors` fails. No test caught it.
3. **Test bug (suite harness)**: the suite's `load/locustfile.py` defines `wait_time` as an int on `LargeUser` while the runner calls `self.user.wait_time()`, so the large load profile crashes with `TypeError: 'int' object is not callable`. No `reports/load.json` was written and the 5 MB create leg of Q1 is unmeasured. Not a build bug. Round 2 did not touch the suite.
4. **Build bug, medium severity**: default store credentials baked into `application.yaml:33-36` (`read-secret`, `update-secret`); a missing `STORE_READ_PASSWORD` or `STORE_UPDATE_PASSWORD` does not abort startup (70c finding 1, SEC-X01, MACH-07 partly; not recorded in DEVIATIONS.md).
5. **Build bug, low severity**: 401, 403 and administrative changes write no audit log line, only counters (OWT-A09 and OWASP-10 partly met; THREATS.md overstates the logging evidence; not recorded in DEVIATIONS.md).
6. **Build bug, low severity (process)**: quality measurement scripts were kept in /tmp instead of the repo (70c nit on NFR-13), so the measurements behind QUALITY.md are not repeatable from the artefact.
7. **Document bugs**: REUSE.md and QUALITY.md claim a compose `stop_grace_period` that `compose.yaml` does not have; REUSE.md omits the catalogue lines http-client and participant-shared-code (REUSE-05 partly); README says 370 tests where QUALITY.md says 378; BUILD-LOG.md's assumptions still say two backend replicas by default while the delivered default is one.
8. **Environment**: 20 HIGH in the own images (pinned base images, no reachable fix, the sandbox forbids package upgrades inside Dockerfiles), plus fuseki 21 CRITICAL + 51 HIGH and keycloak 1 HIGH third-party, all accepted with reasons per D175 and REUSE-08; the shortfall against Q5 is recorded in DEVIATIONS.md. SonarQube did not come up within 420 s; gitleaks and Opengrep were not run.
9. **Environment**: the Keycloak deprecation warning on every token request (the E1 test client configuration).
10. **Unknown**: the single proxy 5xx during the api window (section 3.4). The raw proxy log was not read line by line.

### Regressions

Regression scenarios: **0 passed, 0 failed, 0 not run, of 0**. The register is empty (the input has no regression register, per `COVERAGE.md`). No REG id failed. No REG id is without a scenario, because there are no REG ids at all.

Candidate regressions (build bugs of section 3 not yet in the register), each with the failing check and the right behaviour:

- **Unhandled 500 on POST /vocabularies/searches**: failing check fuzz ST101 on POST /vocabularies/searches (500 "Internal Server Error"; 13 `GlobalExceptionHandler` lines during fuzz). Right behaviour: a decided 4xx problem response per D51 and D52, never 5xx.
- **The 64-parts scenario, conditionally**: failing scenario `More than 64 parts returns one body issue before unknown-field checks` (limits.feature:124). It becomes a candidate regression only if the owner answers R-223 that empty-name parts count toward the 64-part limit; the right behaviour under that answer is 400 with one issue in `body` named `body`, checked before the unknown-field check (D169).

## 7. New spec gaps

Questions for the owners that steps 20 to 30 did not raise. The highest R id referenced by the input decisions is R-222, so these continue at R-223. R-223 to R-232 were already proposed in the earlier report of this run and are carried forward with their current status; R-233 is new in this final report.

1. **R-223** (carried, still failing): Do multipart parts with an empty name count toward the 64-part limit of D169, given D121 says the container ignores them and the request is judged without them? (Raised by limits.feature:124.)
2. **R-224** (carried; the build's interpretation now passes the suite): What control "closes the dialog" of D209 (a Close button, the backdrop, Escape), and may a test rely on its accessible name, given D177 leaves unfixed texts free? The build added a header button named `Close`.
3. **R-225** (carried; the build's interpretation now passes the suite): Which keyboard interaction must the row actions menu support for D209's "reachable by keyboard" (Q6, NFR-10): the WAI-ARIA menu button model the build implemented, or Tab?
4. **R-226** (carried): What must a syntactically malformed Accept header (for example `Accept: ;`) answer: 406 per D63, or 400? D63 lists accepted values but does not cover a malformed header. The build now answers 406.
5. **R-227** (carried): What are the decided thresholds for 414 (request target) and 431 (request head)? The build chose 8192 bytes; no decision fixes a number (recorded as an assumption in BUILD-LOG.md and DEVIATIONS.md).
6. **R-228** (carried): Who may read GET /v1/openapi.yaml? The build made it public like /v1/health; no decision says.
7. **R-229** (carried, from the 70c finding on SOA-05): Where do 503 declarations belong in the published contract for secured operations that depend on the store? The contract declares 503 only for /health.
8. **R-230** (carried, from 70c): What exact availability statement must QUALITY.md carry for D191, as a deliverable check?
9. **R-231** (carried, from 70c findings on SEC-X01 and MACH-07): May a shipped configuration carry default store credentials (the `application.yaml` fallbacks), and should a missing `STORE_READ_PASSWORD` or `STORE_UPDATE_PASSWORD` abort startup (D83, E4)?
10. **R-232** (carried): Does the Q1 p95 target of 300 ms apply per operation at the D99 throughput shape? The final measurement meets it on every operation; the question is the target's scope.
11. **R-233** (new): May the delivered stack default to one backend instance so the D92 fifth-upload 503 is observable through the proxy, when D102 asks the finish line to run with two? The build records the assumption in DEVIATIONS.md and verifies two instances separately.

## 8. Compared with earlier runs

RUN.json names the earlier runs. Their case counts use a different counting basis (cases including outline examples) than this run's 329 scenarios, so the percentages are not directly comparable.

| Run | Result (as recorded in RUN.json) | Notes |
|---|---|---|
| run13 (21 Nov 2026) | 551 of 552 cases | Q1 missed once (list p95 347 ms), axe 0 violations, 1 build bug (D76 multipart, now D169) |
| run12 (20 Nov 2026) | 466 of 470 cases | Q1 met (list p95 280 ms), axe 0 violations, 2 build bugs (D158, D52/D76), 1 test bug |
| run11 (20 Nov 2026) | 547 of 549 cases | Q1 met, axe 0 violations, 1 build bug (D18) |
| run10 (20 Nov 2026) | 527 of 530 cases | two backends, 3 build bugs (D121 drops one) |
| run9 (19 Nov 2026) | 476 of 479 cases | Q1 met at the D99 load, 2 UI failures (D100, D101) |
| run8 to run1 | 463/465, 420/424, 428/432, 463/468, 379/386, 74/74 + 22/22 | earlier history |
| **visteps1 (this run, final)** | **321 passed, 1 failed, 7 not run, of 329 scenarios** | acceptance NOT GOOD ENOUGH; axe 0 violations; two fix rounds repaired 42 of the 43 first-run failures and 2 of the 3 that remained |

Points of comparison. The Q1 list p95 problem from run13 (347 ms) appeared again in this run before round 2 (GET /vocabularies p95 510 ms and POST /vocabularies/searches p95 930 ms at the throughput load) and was fixed; the final step 70 load meets every p95 target. axe is again 0 violations, consistent with run9 to run13. The earlier runs' known build bugs (D76/D169 multipart, D158, D52, D18, D121, D100, D101, D90, D99, D71) do not fail here; D169 still has the open reading question R-223. New in this run: the fuzz server errors (malformed Accept and unhandled 500 paths; the Accept and PATCH ones were fixed in round 2, the searches one is open), the compaction space leak (fixed in round 2), and the D209 dialog issues (fixed in round 2).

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
- Machine, this run: 3.2 h of step time, agent cost 0.12 USD (plus Ollama Cloud tokens, billed by Ollama)
- Baseline without the factory: none in build.yaml (effort_baseline), so no ratio
- Note: nobody logged hours for this component; the people lines read 0 for that reason, not because nobody worked
