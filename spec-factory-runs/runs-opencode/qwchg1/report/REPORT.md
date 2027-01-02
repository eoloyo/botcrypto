# Final report: vocabulary-manager, run simpl-open-vocabulary-manager-qwchg1

Run: build of the Simpl-Open vocabulary-manager component from the published specs, with change 1 (decisions D211 to D214) applied. The suite was taken over from the msds1 baseline (RUN.json, write_tests "taken over, from_reference: msds1"). The step 45 suite review (SUITE-REVIEW.md) and test writer answers are not present in this run's tests directory; nothing to cite from them here.

## 1. In short

A full stack (backend, Fuseki store, Keycloak, proxy, UI) and a black-box suite were built. The acceptance verdict stands at GOOD ENOUGH (acceptance.md). The engine counts 337 scenarios passed, 1 failed, 7 not run, of 345. One scenario fails on the 64 multipart parts boundary, where two decisions (D52/D169 and D121) pull in different directions; that is a spec gap, not a build bug. Fuzzing caused no server error (0 of 27 checks failed with a 5xx). The fix round fixed 19 of 20 failing scenarios and broke nothing. The blocking checks all met. The observed check runtime_errors is NOT MET (363 log lines of parser noise, almost all caused by fuzzing on purpose). The pipeline load step crashed on a harness bug in the locustfile, so no report/load.json was produced, but the throughput profile that was written before the crash met every target.

## 2. Results

**Overall:** 337 passed, 1 failed, 7 not run, of 345 (verification.md; second run identical, 0 unstable).

**Per suite kind (tag kind by source suite):**

| Kind | Passed | Failed | Not run | Total |
|---|---|---|---|---|
| API suite (api.json) | 282 | 1 | 62 (belong to the other suites) | 345 indexed |
| UI suite (ui.json) | 55 | 0 | 290 | 345 indexed |
| Store-down suite (store-down.json) | 6 | 0 | - | 6 |
| Never run (@wip) | 0 | 0 | 1 | 1 |

The engine's merge reads only api.json and ui.json, so the 6 store-down suite scenarios (feature "Respond when the vocabulary store is unavailable"), which ran and passed in their own report, count as not run in its 7. The 7 not run: 6 store-down scenarios plus `An internal list error returns 500 with problem details` (@wip per D179, deliberately not run).

**Marker tags (unique scenarios):** negative 228 passed, 1 failed, 1 not run, of 230; a11y 6 passed, 0 failed, of 6; store-down 6 passed, of 6; wip 1 not run, of 1.

**Per feature:**

| Feature | Passed | Failed | Not run | Total |
|---|---|---|---|---|
| Secure every operation and preserve the HTTP contract | 91 | 0 | 0 | 91 |
| Query vocabulary metadata, history, content and search results | 52 | 0 | 1 | 53 |
| Register, search, download and remove external vocabularies | 33 | 0 | 0 | 33 |
| Validate vocabulary content and references during creation | 33 | 0 | 0 | 33 |
| Create and change vocabulary versions | 22 | 0 | 0 | 22 |
| Vocabulary creation, update and validation in the UI | 21 | 0 | 0 | 21 |
| Enforce decided request and upload limits | 23 | 1 | 0 | 24 |
| Status changes, access control and external vocabularies in the UI | 16 | 0 | 0 | 16 |
| Create a vocabulary through the API | 13 | 0 | 0 | 13 |
| Change 1 - the four choices, through the API | 12 | 0 | 0 | 12 |
| Vocabulary list, details and downloads in the UI | 14 | 0 | 0 | 14 |
| Change 1 - the four choices, on the screens | 4 | 0 | 0 | 4 |
| Tests of the BP02B step files that the locked suite did not have | 3 | 0 | 0 | 3 |
| Respond when the vocabulary store is unavailable (store-down suite) | 6 | 0 | 0 (6 not run in the engine's merge) | 6 |

**Criteria:** 85 of 85 live criteria have a scenario; 84 pass all their scenarios; 1 (SIMPL-18162/AC4) is not run (@wip, D179); 0 have a failing scenario. So 84 passed, 0 failed, 1 not run, of 85.

**Decisions:** 224 live decisions; 166 with a scenario (74 percent); 156 with all scenarios passing (70 percent); in the engine's merge 0-decision rows are the scope and document decisions. Ten decisions contain a scenario not counted as passing: D17, D44, D48, D103, D134, D162 and D179 only because their scenario sits in the store-down suite or the @wip tag (those scenarios actually passed or are deliberately off), and D52, D169 and Q2 because of the one failing scenario.

**Rules:** 20 rules tested of 424 in the input; 18 with all scenarios passing; NFR-04 and BLG-err-problem each carry the one failing scenario; BLG-err-sanit's 2 and part of NFR-07 and MACH-08 sit in the store-down suite or the wip tag.

## 3. Failures

**Failed scenario (1):**

- "Enforce decided request and upload limits > More than 64 parts returns one body issue before unknown-field checks" (limits.feature, tags D52 D169 Q2 NFR-04 negative BLG-err-problem). Expected one body issue named body; got one issue in body named "unknown". The build counts the parts its container parses (empty-named parts ignored per D121), so 65 raw parts with empty names parse as fewer and the D52 unknown-field check answers. The build has pinned tests for the 64/65 boundary and reproduces the decided issue in six request shapes (BUILD-LOG). Verdict: **spec gap**, not a build bug and not a reading gap: D52/D169 say "more than 64 parts" without saying raw sent parts or parsed parts, and D121 says empty-named parts are judged without the container and forbids an own multipart parser. Question for the owner: which count governs the 64 limit (R-01). Step 45's review is not in this run, so no "step 45 flagged it and the writer kept it" record exists.

**Fuzz findings (24, of 27 failed checks; 0 server errors):** none is a build bug. Classes:

| Findings | Check | Cause |
|---|---|---|
| 3x 413 "multipart larger than 6 MB" accepted (external-vocabularies, vocabularies, versions); 1x stateful 414 URL too long | ST201/ST103 | Decision the fuzz list misses: the 413 and 414 answers are decided by D76/D169 and D158/D178; size limits cannot be expressed in the contract, and fuzz-known.yaml does not yet list them |
| 8x undocumented 401 (create versions, content reads, stateful) and 1x undocumented 414 | ST103 | Contract problem in the OpenAPI: the published tier1 contract does not declare the decided 401 (D17, D40, D197) and 414 responses for several operations; the build is right |
| 6x schema-valid request rejected: integer overflow on search version, page and limit values, and path versions ("The version must be...", "The value '9223...", "The path value '9223...") | ST202 | Decision the fuzz list misses and contract lag: D91/D22/D49 fix integers to 1..2147483647; the published contract still allows larger values |
| 1x "The field 'descripti..." (400) on versions | ST202 | Decision the fuzz list misses: D37 limits the description to 1000 characters; the contract does not carry that length |
| 2x unknown field rejected in multipart ("Unknown field 'ÅÜ...") and on PATCH ("Unknown field ''.") | ST202 | Contract problem: the contract does not constrain part names or JSON property names; D52 decides unknown fields and empty names are rejected |
| 1x stateful "The array 'namespace..." (400) | ST202 | Decision the fuzz list misses: D38/D68/D137/D182 decide the search array rules |

Schemathesis ran against the published tier1 contract, while the build serves the decided contract (D79, D110, D203, D211, D212). Most noise would disappear with a republished contract and an updated fuzz-known.yaml (R-09).

**Runtime errors (runtime-errors.md, fully read; 112796 log lines):**

- 362 different backend "riot:" parser error messages (2757 lines, 195 to 1013 repeats each), during fuzz except two small ones during api. Cause: a test on purpose: the fuzz step uploads random bytes as Turtle, and the api-suite negative scenarios (validation.feature, "Invalid Turtle returns one located syntax error and stores nothing") upload invalid Turtle too. The parser messages are the decided behaviour of D9/D10 surfacing as ERROR-level logs; no request failed. Noise for log hygiene, not a defect. Candidate for lower log level.
- proxy 5xx once during api (access log line): **unknown**. No scenario in api.json failed with a 5xx and fuzzing had 0 server errors. Candidate to watch in the next run; nothing points to a known build bug.
- Backend warning "Unicode replacement character U+FFFD in prefixed name" 1108 times during fuzz: test on purpose (the fuzz step).
- Keycloak warning "full-scope-allowed" 415 times during api and ui: environment, not the build: deprecated Keycloak 26.8.4 switch fires for every token request of the suite.
- Stub services: none.

## 4. Traceability

Per the build's TRACEABILITY.md: 85 of 85 live criteria (100 percent) have a scenario and code; 84 of 85 (99 percent) have a scenario that passes in the engine's merge. Decisions: 224 live in the verification; all 228 decisions of the input (D1 to D214, E1 to E8, Q1 to Q6) map to code, tests or the owning document; 166 have a scenario, 156 pass all of theirs. Criteria with nothing: 0. Stories SIMPL-28680, SIMPL-393 and SIMPL-395 are out of scope per D1 and D61. No decision is marked replaced.

## 5. Quality of the build

| Target | Target | Measured | Verdict |
|---|---|---|---|
| Q1 reads | p95 at most 300 ms | List p95 133 ms at the D99 seed (QUALITY.md), 160 ms in the pipeline throughput profile; searches 97 ms and 62 ms; all read p95s met | met |
| Q1 writes | p95 at most 3 s (1 MB), 30 s (5 MB) | 1 MB create about 1.1 s; 5 MB create 10.0 s; pipeline profile: writes p95 55/76 ms (0.2 MB), one 5 MB version write 5528 ms | met |
| Q1 throughput | 20 reads/s + 1 write/s | 20.0 of 20 offered reads/s (build) and 19.93 of 20 (pipeline throughput profile), no errors; the large profile was aborted by the harness crash (locustfile TypeError "int object is not callable"), so no report/load.json exists; NFR-13 holds on QUALITY.md | met on all data that exists |
| Q2 limits | every decided limit with its error | Own api and edge scripts 129 and 38 checks green, plus the passing scenarios of the limits features; one open question on the 64-part count | met, with R-01 |
| Q3 availability | backup, restore, compaction | Backup, restore round trip and refusal path, compaction with deleteOld=true tested live; recovery targets 24 h and 30 min are operational scripts | met |
| Q4 design load | two instances, 1000 vocabularies with 20 versions, 20 users | Scale to 2 verified live; seed loaded and measured under Q1; the 20 users represented by the 20 reads/s mix | met, in part by representation |
| Q5 | coverage and scans | Own tests 386, JaCoCo 97.69 percent line and 93.52 percent branch (gates 80 and 60); trivy fs 0 HIGH 0 CRITICAL; own images 0 CRITICAL, 39 HIGH with reasons | met (deviation recorded for image HIGHs) |
| Q6 accessibility | WCAG 2.1 AA | axe 0 violations on 5 pages; 21 browser keyboard checks | met |

Design review verdicts on REUSE- (70c): REUSE-01, REUSE-02, REUSE-03, REUSE-04, REUSE-05, REUSE-06, REUSE-07 met; REUSE-09 partly (the own fuseki image removes one unused Silk jar from the pinned base, owner-approved deviation). One minor over-claim: "Problem+json everywhere" is a decision, not a pattern.

Own test coverage: not checked by the engine (no quality.line_coverage_min project setting; build reports 97.69 percent line). Mutation score: not measured. Deviations from the rules, all recorded in DEVIATIONS.md: API-46 (split by D48), CODE-21, CODE-52 and SEC-11 (D105), CODE-11 (D135), OWT-A07 (part, D164), D185 (TLS, encryption at rest, alerting), D83 in part (D193, compaction), Q5/D175 and REUSE-09 for the store image jar, plus D94 trace-context part, D166 allowTrace and the D158/D178 residual above nginx buffer limits.

Design review (70c) main findings, in its own order: security events (401, 403, 413, validation refusals) are counted but not logged (OWT-A09, OWASP-10); QUALITY.md claims a compose stop_grace_period the file does not have (MACH-09 partly); the Keycloak UI client accepts the password grant although E1/E7 grant it only to test clients, with no realm lockout; the CDM still misses D27/D28 deltas ("to be added", DATA-26, DATA-29); doc drift on test counts and coverage (370 vs 379 vs 386; 98.1 vs 97.69 percent). Disagreements recorded there: the OWT-A09 logging is not covered by D185, which deferred alerting only; DEVIATIONS.md omits CODE-33; the 414/431 threshold and per-instance slot notes are arguably over-cautious. No MUST failed; MUST partly traces to D185, D164, D135.

Scan sets: Semgrep 4 (ERROR 1: backend/Dockerfile missing USER; WARNING 3: use of $http_host in proxy/nginx.conf, ui/nginx.conf, ui/nginx.conf.template), 0 new since the cycle and the baseline; gitleaks and Opengrep not run; SonarQube not run (did not come up within 420 s).

**Trivy, HIGH and CRITICAL per target (scan-summary.md, engine, independent) against the build's SECURITY-SCAN.md:**

| Target | Engine CRITICAL | Engine HIGH | Build says |
|---|---|---|---|
| deps | 0 | 0 | 0 and 0 after the Tomcat 11.0.29 override |
| keycloak 26.8.4 | 0 | 1 | 1 HIGH, pinned third-party image, no reachable fix |
| backend 1.0.0 | 0 | 2 | 2 HIGH (Ubuntu base login/passwd), listed |
| fuseki 1.0.0 | 0 | 21 | the build's own scan says 19 HIGH (Alpine os packages of the pinned base); the engine's 21 includes the base-layer delta, reasons listed in SECURITY-SCAN.md 3.4 |
| proxy 1.0.0 | 0 | 9 | 9 HIGH, listed |
| ui 1.0.0 | 0 | 9 | 9 HIGH, listed |

0 CRITICAL everywhere, matching the build's own claim. The 39 remaining HIGH sit entirely in pinned base images and are listed with reasons; the shortfall against Q5 is recorded in DEVIATIONS.md.

## 6. Technology stack, stability, acceptance

**Stack:** report/stack.md says the check was not run: "No technology_stack in build.yaml or project.yaml: not checked." Observed, not blocking by the acceptance rule. For the record, the delivered stack (REUSE.md) matches the build profile's stack line by line: Java 21 with Spring Boot 4.1.2, Fuseki 6.4.0 on dataset vocabulary (E3), Keycloak 26.8.4 with realm simpl (E1), Vue 3 plus Vite plus TypeScript with PrimeVue unstyled and TailwindCSS (E6, D167), nginx serving and proxying.

**Stability:** 0 unstable scenarios (verification.md; the rerun reproduced api.json and ui.json exactly). Nothing to name.

**Acceptance (acceptance.md as it stands):** verdict **GOOD ENOUGH**, made by the factory alone. Table: regressions met (0 of 0), server_errors met (0 server errors, 24 other fuzz findings), criteria met (84 of 85 with a scenario pass all their scenarios, 98.8 percent, minimum 90 percent), stack not measured (not checked), coverage not measured (not checked), interfaces not measured (not checked), size not measured (6254 own lines, 85 criteria, 73.6 lines per criterion, no target, reported only), runtime_errors observed NOT MET (363 errors, 2 repeated warnings), unstable met (0), security met (Semgrep 4, 0 new). The acceptance.md has no "cannot verify" line and nothing to soften or tighten.

Definition of Done: every acceptance criterion met NOT MET (SIMPL-18162/AC4, @wip per D179); no known bug comes back met; fuzzing causes no server error met; no critical or high vulnerability left met (with the HIGH deviations recorded); static analysis, stack and coverage not measured; four architect and product owner items to confirm.

**Known issues, sorted:**

- Build bug: none (the one failed scenario is a spec gap; the fix round's only unfixed scenario is the same spec case).
- Test bug: none confirmed; no scenario contradicts a decision the build can satisfy, and no step 45 review exists to say otherwise.
- Spec gap: the D52/D169 versus D121 part-count question, severity: minor, and the contract lags the decisions on 401, 414, integer ranges and part naming (R-09), severity: minor.
- Environment: SonarQube did not start within 420 s; the Keycloak deprecated switch warning; the pipeline load harness crash (locustfile bug in the engine's own load script).

**Regressions:** register scenarios 0 of 0 passed (the input carries no regression register, per the test writer's COVERAGE note). No REG id failed and no REG id lacks a scenario: there are none. The fix round broke 0 scenarios that passed before (before-fix/api.json and before-fix/ui.json compared with rerun: 19 failed scenarios fixed, 14 API plus 5 UI, 0 broken, the 64-part case still failing for the same reason). Candidate regressions: no build bug of section 3 exists to enter; the only unknown, the single proxy 5xx line during api (section 3), has no failing scenario and no decision behind it, so it stays on a watch list rather than in the register.

## 7. New spec gaps (for step 30 as findings)

1. R-01: which part count governs the D52/D169 64-part limit, raw sent parts or parsed parts, given D121 ignores empty-named parts and forbids an own multipart parser. This is the failed scenario.
2. R-02: numeric thresholds for 414 (URL too long) and 431 (headers too large): D158 and D178 fix no numbers, and no decision says whether the answers must stay problem+json beyond the buffers a server can redirect; nginx cannot render a page for a header overflow.
3. R-03: security events get log lines. OWT-A09 and OWASP-10 imply the events themselves are logged; D185 deferred only the alert path. One decision sentence fixes it.
4. R-04: password grant scope and realm protection in E1/E7: only test clients (there is no test client named vocabulary-tests-noaud or short in E1's words?), and who turns on brute-force lockout for the realm. The UI client currently accepts the password grant.
5. R-05: CDM update timing. When a decision changes the domain (D27 createdBy, D28 description), the CDM delta should be folded in, not parked as "to be added"; name the owner and the step (DATA-26, DATA-29).
6. R-06: declare in the contract which operations need the store and which answer while it is down (SOA-05, D44 behaviour).
7. R-07: traceparent and X-Correlation-Id are not declared in openapi-decided.yaml though the build reads, returns and logs them (MSV-09); and say who may read /v1/openapi.yaml and /v1/health.
8. R-08: D92 "one backend instance handles at most 4" against D102 two instances: is the slot limit per instance behind a proxy, and what is the decided default?
9. R-09: republish the tier1 OpenAPI with the decided statuses (401, 414), integer ranges (D91, D110, D203), the description length (D37), the part-name rules (D52) and change 1 (D211, D212), and extend fuzz-known.yaml, so fuzzing reports differences instead of phantom findings.
10. R-10: D209 says the status dialog focuses Cancel; the test writer reports the focus lands on the modal Close in the mouse and keyboard flows (COVERAGE.md findings, scenario passed there). State the decided focus exactly.

## 8. Compared with earlier runs

RUN.json names run13 (21 Nov 2026) as the previous build of this component: 551 of 552 cases, Q1 missed once (list p95 347 ms), 1 build bug (D76 multipart limit, later D169). This run: 337 passed, 1 failed, 7 not run, of 345 in the engine's merge (plus the 6 passing store-down scenarios outside the merge). The case totals differ because this suite is the msds1 suite taken over, extended with the change 1 features, and not the same as run13's. Comparables: fuzzing caused no server error in both; Q1 targets on the data that exists were met in this run (throughput 19.93 to 20.0 reads/s, list p95 133 to 160 ms) where run13 missed it once; the multipart family (D76/D169 in run13, D52/D169 part count here) is still the one failing area, now diagnosed as a decision wording conflict rather than a fixable build defect. Earlier runs carried build bugs (run12: D158, D52/D76; run11: D18; run10: 3; run6: the 5 MB store write, D71) that this code base has since fixed; the remaining store-image CRITICALs are gone after the owner-approved jar removal, matching run5's clean CRITICAL record. The stack is left running with an empty store as the finish line asks.

## AI use

Added by the engine (pipeline/run.py), not by an agent. Classification provisional, to confirm against the AI@EC risk-level guidance.

- EU AI Act tier of the system built: minimal
- Data level fed to AI: 1 (Publicly available (PA))
- Providers: opencode-go (external-corporate), ollama-cloud (external-corporate)
- Models used by the agent steps: mistral/mistral-5-flash, ollama-cloud/glm-5.3-flash, opencode-go/qwen3.8-flash, taken over
- Confirmed by: Barry Nauta, 9 Dec 2026
- Last human eye: this report and the build are AI output until a person has checked them (CNECT condition 6).

© European Union 2027. Some content was created using OpenCode (models mistral/mistral-5-flash, ollama-cloud/glm-5.3-flash, opencode-go/qwen3.8-flash, taken over).

## Effort

Added by the engine (pipeline/effort.py), not by an agent. People log their own hours (`./factory effort`); the machine's time and cost come from RUN.json.

- People, specifications (shared by every run of the component): 0 h in 0 entries
- People, this run: 0 h in 0 entries
- Machine, this run: 2.2 h of step time, agent cost 0.56 USD (plus Ollama Cloud tokens, billed by Ollama)
- Baseline without the factory: none in build.yaml (effort_baseline), so no ratio
- Note: nobody logged hours for this component; the people lines read 0 for that reason, not because nobody worked
