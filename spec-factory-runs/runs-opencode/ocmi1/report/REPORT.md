# Vocabulary Manager final report: simpl-open-vocabulary-manager-ocmi1

## 1. In short

The run built a Vocabulary Manager with a Spring Boot API, Vue 3 UI, Keycloak, Fuseki TDB2, nginx, and two backend replicas. It includes internal and external vocabulary management, versions, status changes, validation, search, downloads, accessibility checks, backup and restore, and security scans.

Step 70a reports **184 passed, 12 failed, 9 not run, of 205 scenarios**. Its result files omit the separate store-down run. Including that run gives **186 passed, 16 failed, 3 not run, of 205 scenarios**. The acceptance verdict remains **NOT GOOD ENOUGH**, exactly as issued.

The main points are:

- **74 criteria passed all their scenarios, 10 had a failure, 1 was not run only, of 85 live criteria.** This is 87.1% fully passing, below the 90% acceptance minimum.
- One current scenario failure is a build bug. An external namespace declaration does not produce the warning required by D12.
- The other current failures are test bugs. They include escaped N-Triples expectations, unmapped names in expected texts, a fragile date test, an impossible two-instance upload-slot test, and a store-down tag error.
- The independent load run executed zero requests. Q1 is therefore not measured on the final stack, despite an earlier build-owned load report that passed.
- Fuzzing found no server error. Its 15 remaining findings are published OpenAPI contract problems where the build follows later decisions.
- Own images and dependencies have zero HIGH or CRITICAL findings. Keycloak has one accepted HIGH finding.
- No regression register was supplied. One new candidate regression is identified below.

Source note: no `build/work/BUILD-LOG.md` exists. I used `report/RUNLOG.md`, `docs/final-report.md`, and `docs/QUALITY.md`. The build traceability file is lowercase `build/work/docs/traceability.md`.

## 2. Results

### Scenario totals

| Evidence basis | Passed | Failed | Not run | Total |
|---|---:|---:|---:|---:|
| Step 70a and acceptance | 184 | 12 | 9 | 205 |
| All executed evidence, including store-down | 186 | 16 | 3 | 205 |

`report/verification.json` lists only `api.json`, `ui.json`, and `load.json` as result files. It does not include `store-down.json`. Consequently, step 70a marks all six store-down scenarios not run. The separate file contains two passes and four failures.

`RUNLOG.md` says 75 criteria were fully passing in one summary line. The actual `verification.json`, `verification.md`, and `acceptance.md` say 74. This report uses 74.

### Results per feature

These rows include the separate store-down evidence. Every row gives passed, failed, not run, out of the total.

| Feature | Passed | Failed | Not run | Total |
|---|---:|---:|---:|---:|
| Authentication, authorisation and routing | 21 | 0 | 0 | 21 |
| Behaviour when the store is down | 2 | 4 | 0 | 6 |
| Concurrent writes and upload slots | 3 | 1 | 1 | 5 |
| Creating a new vocabulary version | 14 | 1 | 0 | 15 |
| External vocabulary registration and lookup | 15 | 0 | 0 | 15 |
| Health and operational endpoints | 3 | 0 | 0 | 3 |
| Protocol, limits and request validation | 11 | 0 | 1 | 12 |
| Syntax and semantic validation | 18 | 4 | 0 | 22 |
| Vocabulary Management UI | 54 | 0 | 0 | 54 |
| Vocabulary and version status changes | 8 | 2 | 0 | 10 |
| Vocabulary content download | 4 | 0 | 0 | 4 |
| Vocabulary creation, retrieval and version history | 12 | 3 | 0 | 15 |
| Vocabulary list, filtering, sorting and paging | 13 | 1 | 1 | 15 |
| Vocabulary search operations | 8 | 0 | 0 | 8 |
| **Total** | **186** | **16** | **3** | **205** |

### Results per execution kind and tag kind

The first table uses mutually exclusive execution kinds. The second uses overlapping tags, so its rows must not be added together.

| Execution kind | Passed | Failed | Not run | Total |
|---|---:|---:|---:|---:|
| Default API, excluding `@ui`, `@wip`, and `@store-down` | 130 | 12 | 1 | 143 |
| `@ui` | 54 | 0 | 0 | 54 |
| `@wip` | 0 | 0 | 2 | 2 |
| `@store-down`, from its separate run | 2 | 4 | 0 | 6 |
| **Total** | **186** | **16** | **3** | **205** |

| Overlapping tag kind | Passed | Failed | Not run | Total |
|---|---:|---:|---:|---:|
| Any acceptance criterion tag | 102 | 9 | 1 | 112 |
| `@negative` | 81 | 15 | 1 | 97 |
| `@a11y` | 6 | 0 | 0 | 6 |
| Any tested rule tag | 35 | 6 | 0 | 41 |

### Results per tested rule tag

| Rule | Passed | Failed | Not run | Total |
|---|---:|---:|---:|---:|
| API-45 | 1 | 0 | 0 | 1 |
| API-46 | 1 | 0 | 0 | 1 |
| API-47 | 1 | 0 | 0 | 1 |
| BLG-err-problem | 18 | 5 | 0 | 23 |
| BLG-hlth-res | 1 | 0 | 0 | 1 |
| BLG-prb-type | 1 | 0 | 0 | 1 |
| NFR-04 | 3 | 1 | 0 | 4 |
| NFR-07 | 1 | 1 | 0 | 2 |
| NFR-08 | 1 | 0 | 0 | 1 |
| NFR-10 | 6 | 0 | 0 | 6 |
| OWA-API3 | 1 | 0 | 0 | 1 |
| OWT-A05 | 1 | 0 | 0 | 1 |
| OWT-A07 | 7 | 0 | 0 | 7 |

Step 70a reports BLG-err-problem as 18 passed, 4 failed, 1 not run, of 23. It reports NFR-07 as 1 passed, 0 failed, 1 not run, of 2. The table above includes the separate store-down result.

### Criteria covered and passing

| Criteria measure | Passed all | With a failure | Not run only | Total |
|---|---:|---:|---:|---:|
| Live criteria | 74 | 10 | 1 | 85 |

Additional coverage measures:

- **85 passed coverage checks, 0 failed, 0 not run, of 85** have at least one scenario.
- **81 passed, 4 failed, 0 not run, of 85** have at least one passing scenario.
- **74 passed, 11 not fully passing, 0 not run, of 85** have all their scenarios passing.

The four criteria with no passing scenario are:

- `SIMPL-18162/AC4`: its only scenario is `@wip` under D179.
- `SIMPL-18168/AC2`: failed expected not-found text.
- `SIMPL-18173/AC2`: failed escaped N-Triples expectation.
- `SIMPL-18175/AC2`: failed expected not-found text.

### Decisions covered and passing

| Evidence basis | Passed all scenarios | With a failure | Not run or not fully run | Total |
|---|---:|---:|---:|---:|
| Step 70a decisions | 127 | 27 | 70 | 224 |
| All executed evidence | 128 | 29 | 67 | 224 |

For step 70a, **163 passed coverage checks, 61 failed, 0 not run, of 224 decisions** have a scenario. **156 passed, 68 failed, 0 not run, of 224** have at least one passing scenario.

Including store-down, 163 decisions still have a scenario and 157 have at least one pass. D149 becomes fully passing. D44 and D162 gain failures. D170 gains a pass. These combined figures do not change the issued acceptance verdict.

### Fix round

The fix round compared 18 failed or errored API scenarios before the fix with the later result.

- Before: **125 passed, 17 failed, 63 not run, of 205 API scenarios**. The not-run count is 62 skipped plus one error.
- After: **130 passed, 12 failed, 63 not run, of 205 API scenarios**.
- UI before and after: **54 passed, 0 failed, 151 not run, of 205 scenarios**.

It fixed five scenarios:

1. `An expired token is rejected`.
2. `Internal search returns latest and version references in request order without paging links`.
3. `A validation report with more than 1000 issues is truncated to 1000`.
4. `Create resolves aliases, ignores the vocabulary itself and uses the highest version for name-only references`.
5. `New version resolves aliases, ignores the vocabulary itself and uses the highest version for name-only references`.

It left 12 failed scenarios and one errored scenario. Eleven of the 12 failures are test bugs described below. The remaining failure, the missing D12 external-reference warning, is a build bug that the code writer incorrectly dismissed. The errored query-parameter scenario lacks a snapshot setup step.

No scenario that passed before the fix failed afterward. The status comparison found only the five changes from failed to passed. All 54 UI scenarios stayed passing.

## 3. Failures

### Failing and errored scenarios

| Scenario | Result | Classification and cause |
|---|---|---|
| `A fifth concurrent upload gets the upload slot 503 with Retry-After` | Failed | **Test bug.** All five requests returned 201. D92 sets four slots per backend instance, while D102 requires two instances. One API URL cannot prove per-instance exhaustion. Step 45 flagged this as SR-03. The test writer rejected the fix and kept the scenario. `ApiFilterTest` covers the fifth request on one controlled instance. |
| `Date filters accept a day and a UTC date-time and reject invalid values` | Failed | **Test bug.** At `list.feature:115`, the creation date plus one second returned total 1 instead of 0. The test waits 1200 ms between creates but D58 stores timestamps only to the second. The second vocabulary can legitimately occupy the plus-one-second value. The test is timing dependent. |
| `Changing the status of an unknown vocabulary returns 404` | Failed | **Test bug.** The expected detail uses logical `UnknownStatusName`. The request contains the run-prefixed mapped name, and the build returns that full name. D66 requires the requested name. |
| `Invalid version status requests return the decided errors` | Failed | **Test bug.** Same unmapped-name error as above. The actual detail contains the full run-prefixed name required by D66. |
| `S1 reports a literal for an object property with an N-Triples location` | Failed | **Test bug.** The expected location contains backslashes before the literal quotes. The actual location has the N-Triples quotes required by D140 and D181. |
| `S1 location writes a language tagged literal in N-Triples form` | Failed | **Test bug.** Same escaped-quote error. The actual `"hello"@en` form is correct. |
| `All semantic errors are returned in a single response` | Failed | **Test bug.** Same escaped-quote error. The response contains the semantic issues, but the expected literal location does not match. |
| `Blank nodes in S1 locations use the decided forms` | Failed | **Test bug.** Same escaped-quote error. The response contains both `_:b1` and `[]` forms required by D199. |
| `Invalid new version data is rejected and leaves the existing version unchanged` | Failed | **Test bug.** Same escaped-quote error in the S1 location assertion. |
| `A semantic error returns a structured validation report and stores nothing` | Failed | **Test bug.** Same escaped-quote error in the S1 location assertion. |
| `An external reference gives a validation warning on creation and is not stored` | Failed | **Build bug, major.** The fixture declares `ext: <https://external.example/ns/>`. D12 defines a reference as a declared namespace. This namespace is external, unregistered, non-W3C, and not the vocabulary's own subject namespace. The 201 response must contain one `externalReferenceSkipped` warning at `prefix 'ext' -> 'https://external.example/ns/'`. The build returned `validationWarnings: []`. This is also a reading gap because the build had D12. It is not a spec gap. |
| `An unknown vocabulary returns 404 on details and version history` | Failed | **Test bug.** The expected detail omits the run prefix. The actual detail preserves the full requested name as D66 requires. |
| `Listing vocabularies with the store down returns 503 with Retry-After` | Failed in separate run | **Test bug.** Expected 503, got 200 with main-stack data. The scenario used the main API because of the tag error explained below. |
| `Creating a vocabulary with the store down returns 503 with Retry-After` | Failed in separate run | **Test bug.** Expected 503, got 201 against the main API. |
| `Reading a vocabulary and searching with the store down returns 503` | Failed in separate run | **Test bug.** Expected 503, got 404 from the main API. The first failed assertion stopped the scenario before the search. |
| `Health reports DOWN with 503 when the store does not answer` | Failed in separate run | **Test bug.** Expected 503 DOWN, got 200 UP from the main API. |
| `Query parameters are rejected on POST, PATCH and DELETE operations` | Error, counted not run | **Test bug.** The scenario compares against `queryWriteBefore`, but never executes the step that remembers that state. The rejection checks themselves passed before the missing snapshot caused the error. |

All six store-down scenarios used the wrong base URL. `features/environment.py:21` checks for `"@store-down"`. Behave supplies `store-down` without `@`. The condition is therefore false and the harness uses `API_URL`, not `STORE_DOWN_API_URL`. I confirmed this with the installed Behave parser. The two passing store-down scenarios also ran against the main API, so they do not prove check ordering before an unavailable store.

The build's separate runtime evidence records health 503 DOWN and admin list 503. That evidence does not repair the invalid behave run, but it means these four failures are not proof of a build bug.

### Other not-run scenarios

- `The list reports an internal error with details (fault injection record)` is `@wip`. D179 forbids the required fault injection. This leaves `SIMPL-18162/AC4` without a passing scenario.
- `A status-change receipt older than one hour is removed on a later write` is `@wip`. D176 receipt removal is internal store state with no HTTP representation. Store-level tests own this check.

### Fuzz findings

The independent run generated 33,063 cases. It reported **21 failed checks, 6 explained by decisions, 15 findings, 0 server errors, of 21 failed checks**. `fuzz.json` says 20 operations, while the console says 19 selected out of 19 total.

The six explained checks are two binary-versus-Turtle cases under D9, two size-before-shape cases under D51, one trimmed description case under D37, and one relaxed name-filter case under D19.

All 15 remaining findings are **contract problems in the published OpenAPI**, not observed build bugs. The build follows the later decisions. `fuzz-known.yaml` already names most of these decisions, but the step 70 explanation logic did not apply them to these rows.

| Operation and check | Generated condition | Cause |
|---|---|---|
| `POST /external-vocabularies/content`, ST202 | Unknown Unicode JSON property rejected with 400 | **Contract problem.** `ExternalVocabularyContentRequest` allows additional properties. D52 requires rejection even when the schema does not say `additionalProperties: false`. |
| `POST /vocabularies/searches`, ST202 | `version: 9223372036854775808` rejected | **Contract problem.** The published integer has no int32 maximum. D91 and D203 require signed 32-bit integers. |
| `GET /content/{vocabularyName}/versions/{version}`, ST202 | Version `9223372036854775808` rejected | **Contract problem.** D49, D91, and D203 require a positive int32 version. The published path schema is wider. |
| `GET /external-vocabularies`, ST202 | `pageSize=9223372036854775808` rejected | **Contract problem.** D22 and D91 set pageSize maximum 100 and int32 range. The published schema states only minimum 1. |
| `GET /vocabularies`, ST202 | `page=2624259748` rejected | **Contract problem.** D91 and D203 cap page at 2147483647. The published PageQuery has no maximum or int32 format. |
| `GET /vocabularies/{vocabularyName}/versions`, ST202 | Very large pageSize rejected | **Contract problem.** Same D22 and D91 schema gap. |
| `GET /vocabularies/{vocabularyName}/versions/{version}`, ST202 | Very large version rejected | **Contract problem.** Same D49, D91, and D203 schema gap. |
| `PATCH /vocabularies/{vocabularyName}`, ST202 | Empty-property-name input rejected | **Contract problem.** D52 requires unknown-property rejection. The published request schema permits the extra property. |
| `PATCH /vocabularies/{vocabularyName}/versions/{version}`, ST202 | Very large version rejected | **Contract problem.** Same D49, D91, and D203 schema gap. |
| Stateful `POST /external-vocabulary/searches`, ST202 | `namespaceUris: []` rejected | **Contract problem.** D38 requires at least one entry in each array that is present. The published external arrays have no `minItems: 1`. |
| Stateful `POST /vocabularies`, ST103 | 401 not documented | **Contract problem.** D17, D39, and D40 require 401 on secured operations. The published operation response list omits it. |
| Stateful `GET /vocabularies`, ST103 | 401 not documented | **Contract problem.** Same D17 and D39 gap. |
| Stateful `GET /external-vocabularies`, ST103 | 401 not documented | **Contract problem.** Same D17 and D39 gap. |
| Stateful `POST /external-vocabularies`, ST103 | 401 not documented | **Contract problem.** Same D17 and D39 gap. |
| Stateful `POST /external-vocabulary/searches`, ST103 | 401 not documented | **Contract problem.** Same D17 and D39 gap. |

These are not new questions for the owners. D203 already asks for int32 and maxima in the published OpenAPI. D38 already asks for search array limits. D39 records the 401 delta. D52 already decides unknown-property behavior.

The build's `docs/fuzz-evidence.json` claims 27,055 passing cases and zero failures in 240 seconds. That is a different, earlier build-owned run. It does not agree with the final independent 300-second run and does not erase these findings.

### Runtime errors

- **Errors: 0.** No runtime error line was reported.
- **Repeated warning, cause unknown:** Keycloak logged `org.keycloak.protocol.oidc.endpoints.TokenEndpoint.full-scope-allowed` 125 times during the UI window. The message says that a client has the deprecated full-scope-allowed switch enabled. The 54 passing `@ui` scenarios explain when token requests occurred, but no scenario intentionally provokes this warning and no inspected evidence identifies the client or an intended exception. It is not called harmless.

The collector read 75,904 log lines and marks `partly_read` and `not_read` as empty. I read the runtime summary and JSON, not every raw log line.

## 4. Traceability

| Live criterion measure | Result |
|---|---|
| At least one scenario | **85 passed, 0 failed, 0 not run, of 85**, 100% |
| At least one passing scenario | **81 passed, 4 failed, 0 not run, of 85**, 95.3% |
| All scenarios passing | **74 passed, 11 not fully passing, 0 not run, of 85**, 87.1% |
| Code claimed by the build | All story groups have implementation rows in `docs/traceability.md`. This is story-level evidence, not a criterion-to-code map. |

Criteria with nothing:

- **No scenario:** none.
- **No passing scenario:** `SIMPL-18162/AC4`, `SIMPL-18168/AC2`, `SIMPL-18173/AC2`, and `SIMPL-18175/AC2`.
- **No claimed implementation at story level:** none.
- **Direct criterion-to-code evidence:** not supplied for any criterion as a separate link. The build's story table claims implementation for all 85, but that is not an independent code coverage measurement.

`SIMPL-18162/AC4` has build unit-test claims for its 500 handler, but its only behave scenario is `@wip`. D176 and D124 also rely on unit tests rather than observable HTTP behavior.

## 5. Quality of the build

### Quality targets

| Target | Target value | Measured value | Verdict |
|---|---|---|---|
| Q1 response time and throughput | Reads p95 at most 300 ms. Creates and versions p95 at most 3 s up to 1 MB and 30 s at 5 MB. Sustain 20 reads/s and 1 write/s with no errors at Q4 load after warm-up. | Final `report/load.json`: 0 read requests, 0 write requests, no operations, offered 20 reads/s and 1 write/s. Duration is incorrectly 1,798,383,373.722 seconds. Earlier build evidence reports 20 reads/s and 1 write/s for 300 seconds, highest read p95 199.393 ms, highest write p95 1335.057 ms, and 5 MiB writes at most 15.198 seconds. | **Not measured on the final stack.** The earlier build evidence passes, but the independent final run is invalid. |
| Q2 limits | Every decided limit has a defined error and tests at the limit and above it. | `@Q2`: **9 passed, 1 failed, 0 not run, of 10 scenarios**. The failure is the non-deterministic two-instance upload-slot test. The controlled unit test passes. | **Partly measured.** Most limits pass. The slot scenario does not verify the target. |
| Q3 availability and recovery | Availability 99.5% in office hours. RTO 30 minutes, RPO 24 hours. Daily backup and a restore round trip. | Availability not measured. Restore checked 322,283 quads in 31.214 seconds. Compaction took 8.385 seconds. Read and update users received 403 for compaction. | **Recovery evidence passes. Availability not measured.** D191 gives the production-monitoring reason. External backup copying and schedule installation are not proven. |
| Q4 design load and scaling | 20 governance users, 1000 vocabularies with 20 versions each, files up to 5 MB, 10 consuming services, at least two backends. | Build evidence seeded 1000 by 20 and records 20 governance users, 10 search consumers, and two healthy backends serving 42 and 44 requests. The final independent load harness did not finish seeding or start measurement. | **Build evidence passes. Final independent measurement not confirmed.** |
| Q5 maintainability | Backend line coverage at least 80%, branch coverage at least 60%, no HIGH or CRITICAL in own images and dependencies, at most one store query for reference checking per upload. | JaCoCo: 97.86% lines and 87.11% branches. Own targets: 0 CRITICAL and 0 HIGH. Keycloak has one accepted HIGH outside own targets. The reference-query bound is claimed in build documents but not independently measured in step 70. | **Coverage and own scans pass. Reference-query bound not independently confirmed.** |
| Q6 accessibility | WCAG 2.1 AA, no axe violations on list, details, and both forms, every action keyboard reachable. | `@a11y`: **6 passed, 0 failed, 0 not run, of 6 scenarios**. Build evidence covers six routes with zero violations, two manual incomplete reviews, and listed keyboard paths. `@Q6`: **9 passed, 0 failed, 0 not run, of 9 scenarios**. | **Pass for the checked routes and keyboard paths.** This is not an independent proof of every possible action. |
| NFR-13 evidence completeness | Every Q target is measured or has a stated reason for not being measured. | Q3 availability has reason D191. The final Q1 run has zero requests and no valid measurement reason in `load.json`. | **Not met in the final evidence pack.** This disagrees with 70c, which marked NFR-13 met from `docs/QUALITY.md`. |

The Q1 failure is a test harness bug. `on_test_start` seeds 1000 vocabularies with 20 versions each before setting `STARTED_AT` and `READY`. The 300-second runtime expires during that setup. `STARTED_AT` remains zero, which explains the epoch-sized duration, and no user starts work.

### Own tests and coverage

- Backend: 116 tests passed. JaCoCo reports 2428 covered lines out of 2481, 97.86%, and 858 covered branches out of 985, 87.11%.
- UI: 20 Vitest tests passed. Coverage is 49.09% lines, 48.61% statements, 50.49% branches, and 39.68% functions. Q5 sets no UI threshold.
- Mutation score: **not measured**. No mutation report was found.
- `report/coverage.md` says coverage is not checked because `quality.line_coverage_min` is absent. This is an acceptance-tool configuration result. It does not erase the Q5 target or the measured JaCoCo values.
- Size: 6081 own lines in 37 files and 4696 test lines in 21 files. This is 71.5 own lines per criterion. No size target is set.

### Reuse

`REUSE.md` records Keycloak 26.8.4, Fuseki 6.4.0 with TDB2, nginx, Vue 3.5.42, PrimeVue 4.4.1 unstyled, TailwindCSS 4.1.17, Nimbus, Jena, and N3. It rejects PostgreSQL, Kafka, MinIO, Neo4j, EDC, and OpenBao for the decided local scope.

70c gave **5 met, 3 partly, 0 not met, of 8 REUSE rules**:

| Rule | 70c verdict | Reason |
|---|---|---|
| REUSE-01 | Met | Nimbus, Keycloak, and JDK cryptography are reused. |
| REUSE-02 | Partly | Hand-written query parsing, Turtle prefix scanning, pagination links, and Content-Disposition parsing remain. |
| REUSE-03 | Met | Fuseki, Keycloak, nginx, and Resilience4j are reused. |
| REUSE-04 | Met | HTTP, OpenAPI, OIDC, JSON, problem+json, and traceparent are used. |
| REUSE-05 | Met | Every catalogue capability has a reuse choice or reason. |
| REUSE-06 | Partly | Pattern locations are incomplete and the claimed anti-corruption adapter does not exist. |
| REUSE-07 | Partly | The contract-test claims exceed what the test checks. |
| REUSE-09 | Met | Configuration and extension points are used without vendored framework source. |

### Main 70c findings and disagreements

70c reviewed 160 rules: **97 met, 31 partly, 11 not met, 21 not applicable, of 160**. For MUST rules it found **31 met, 13 partly, 9 not met, 5 not applicable, of 58**.

Main findings:

1. `OperationsContractTest` compares two copies of `openapi-decided.yaml` and the `Operations` table. It does not compare Spring MVC, nginx, or the published contract. This contradicts REUSE-07 and the build traceability claims.
2. DATA-26 and DATA-29 are MUST and not met. The frozen CDM and decided API have drifted, and these deviations are absent from `DEVIATIONS.md`.
3. OWT-A09, OWASP-10, and CODE-20 are not met. Login failures, denials, status changes, and administrative changes are not logged.
4. MACH-07 and NFR-11 are partly met. The UI bundle contains `localhost:8193`, and realm redirects contain `localhost:4433`.
5. The decided OpenAPI has a malformed `Retry-After` header schema. `type:` contains an object instead of `integer`.
6. D188 remains open. Status and date sorts scan all matching rows before paging.
7. ARCH-07 and ARCH-19 are partly met because Fuseki and Keycloak remain single points of failure. ARCH-22 is not met because no registry entry is delivered. OPS-37 is not met because no pipeline file exists.
8. OWT-A04 and ARCH-17 are not met for plain HTTP and no encryption at rest. D185 records the platform deviation.

Disagreements with build documents:

- REUSE-06 and REUSE-07 overstate the adapter and contract test.
- DATA-26 and DATA-29 are missing from the deviation list.
- OWT-A09, OWASP-10, and CODE-20 are broader than the documented alerting deferral.
- MACH-07 and NFR-11 overstate environment-driven configuration.
- ARCH-07 and ARCH-19 omit the single-store and single-IdP risks.
- CODE-55 omits the absence of Python and shell lint and format rules.
- 70c says DATA-10 is met, while `DEVIATIONS.md` lists it as a deviation.
- 70c says only failed-token limiting is missing from OWT-A07, not the whole rule.
- The build claims passing load, fuzz, and store-down evidence that the final independent outputs do not confirm.

### Deviations from the rules

`DEVIATIONS.md` records:

- API-46 under D48 for decided problem types.
- CODE-21, CODE-52, and SEC-11 under D105 for log format and shipping.
- CODE-11 under D135 for concrete collaborators.
- OWT-A07 under D164 for failed-token limiting.
- OWT-A04, API-25, ARCH-17, and OWT-A09 under D185 for TLS, encryption at rest, and platform alerting.
- DATA-10, DATA-12, and DATA-14 under D117 and D207.
- CDM warning codes under D10 and D207.
- D3 and D208 for non-cascading deprecation.
- D95 and D135 provisional status under D187.
- Missing Figma input for visual design.
- D188 for non-indexed status and date sorting.
- D191 for unmeasured availability.

70c adds unrecorded concerns for DATA-26, DATA-29, CODE-20, ARCH-22, OPS-37, and the malformed OpenAPI schema.

### Independent scans versus the build's scan record

| Target | Independent CRITICAL | Independent HIGH | Build `SECURITY-SCAN.md` position |
|---|---:|---:|---|
| Dependencies | 0 | 0 | Matches. Backend and UI dependency scans report zero HIGH and CRITICAL. |
| Keycloak 26.8.4 | 0 | 1 | Accepted under D175. CVE-2026-91403 affects `java-21-openjdk-headless`. No fixed package is available. The image is pinned and exposed only on loopback and the internal network. |
| Backend image | 0 | 0 | Matches. The build also lists 95 MEDIUM and 17 LOW findings. |
| Store image | 0 | 0 | Matches. The build says it removed the base image's 21 CRITICAL and 51 HIGH findings by removing Silk ARQ and applying local package fixes. |
| UI image | 0 | 0 | Matches. The build lists 1 MEDIUM finding. |

Two scans of the raw id `253be0f19a33` failed because the id was treated as a Docker Hub image name and authentication failed. The tagged backend image was scanned successfully.

Semgrep, gitleaks, and Opengrep were not run. The acceptance security row says met because there are zero new findings since the start of the cycle. That is the issued result, not proof that those scanners ran.

Sonar reports quality gate OK, with 2 bugs, 2 vulnerabilities, 0 security hotspots, 5 code smells, and 0.4% duplicated lines. The two major bugs are java:S6218 at `Model.java:184` and `VocabularyService.java:193`. Other findings include java:S1845 at `RequestValidation.java:54`, javascript:S2245 in `ui/tests/accessibility.mjs:17`, and docker:S6471 for the root nginx image user.

## 6. Technology stack, stability, acceptance, and regressions

### Technology stack

`report/stack.md` says **not checked** because neither `build.yaml` nor `project.yaml` contains `technology_stack`.

Therefore:

- There are no checked matches or mismatches to report.
- No decision-based mismatch exception was needed or evaluated.
- `RUN.json` names Java 21, Spring Boot 4, Maven, Fuseki, Keycloak, Vue 3, Vite, TypeScript, PrimeVue, TailwindCSS, and nginx as the build profile. That profile is not a completed `check_stack.py` verification.
- Acceptance marks stack as **observed, not measured**. A mismatch would not block by default.

### Stability

`verification.md` names **no unstable scenarios**. The second API and UI runs preserved the same counts. There is no scenario for which to assign a test or build cause.

The separate store-down run was not part of that stability comparison.

### Acceptance

**Verdict: NOT GOOD ENOUGH.**

Made by: factory alone, with no hand fix recorded. This report does not soften or tighten that verdict.

| Check | Blocking | Result | Detail |
|---|---|---|---|
| regressions | yes | met | 0 of 0 regression scenarios passed |
| server_errors | yes | met | 0 server errors, 15 other fuzz findings |
| criteria | yes | NOT MET | 74 of 85 live criteria with a scenario pass all their scenarios (87.1%, minimum 90%); 0 live criteria have no scenario |
| stack | observed | not measured | technology stack: not checked (no technology_stack in project.yaml: not checked) |
| coverage | observed | not measured | own line coverage: not checked (no quality.line_coverage_min: not checked) |
| interfaces | observed | not measured | interfaces: not checked (no WireMock mappings, no stub journal read and no neighbour contract in the input) |
| size | observed | not measured | size: not checked (6081 own lines, 85 criteria, 71.5 lines per criterion, no target) |
| runtime_errors | observed | met | runtime errors: 0 different errors and 1 repeated warning during api, ui, fuzz |
| unstable | observed | met | 0 unstable scenarios |
| security | observed | met | Semgrep not run; gitleaks not run; Opengrep not run; 0 new since the start of the cycle |

`acceptance.json` has `cannot_verify: false` and no reasons. There is no “cannot verify” line to repeat.

Definition of Done as issued:

| Item | Result | Detail |
|---|---|---|
| Every acceptance criterion is met | NOT MET | 74 of 85 live criteria pass all their tests |
| No known bug comes back | met | 0 of 0 regression scenarios passed |
| Fuzzing causes no server error | met | 0 server errors, 15 other findings |
| No critical or high vulnerability is left | met | From the security check: scanners not run and 0 new findings |
| Static analysis quality gate | not checked | Not checked by SAIL |
| Unit tests and own line coverage | not measured | No `quality.line_coverage_min` |
| Agreed technology stack | not measured | No `technology_stack` |
| Non-functional requirements | to confirm | Architect confirmation required |
| Known bugs fixed or accepted | to confirm | Product-owner confirmation required |
| User and operator documentation | to confirm | Product-owner confirmation required |
| Product-owner story acceptance | to confirm | Product-owner confirmation required |
| Code and documents committed and pushed | to confirm | Architect confirmation required |

### Known issues

| Kind | Severity | Issue |
|---|---|---|
| build bug | major | D12 external-reference warning missing in `An external reference gives a validation warning on creation and is not stored`. |
| build bug | major | Security and audit events are not logged, contrary to OWT-A09, OWASP-10, and CODE-20. |
| build bug | major | D188 constant-cost indexed paging is not met for status and date sorts. |
| build bug | major | The decided OpenAPI `Retry-After` schema is malformed. |
| build bug | major | Two java:S6218 findings can make array content inconsistent in `equals`, `hashCode`, and `toString`. No scenario isolates the runtime impact. |
| build bug | minor | UI Keycloak URL and realm redirects are baked to localhost, contrary to the portability intent of MACH-07 and NFR-11. |
| build bug | minor | `REUSE.md` claims an anti-corruption adapter that does not exist. |
| build bug | minor | Python operations scripts and shell scripts have no lint or format configuration under CODE-55. |
| build bug | minor | PRIN-01 and PRIN-02 identify production-dead alternative store methods and `Problems.mutableIssues`. |
| test bug | major | Step 70a omits `store-down.json`, hiding four failures and marking six executed scenarios not run. |
| test bug | major | Four store-down scenarios and two false-positive passes used the main API because of the `@store-down` tag error. |
| test bug | major | The load harness spends the measurement window seeding and executes zero requests. |
| test bug | major | Six scenarios have escaped-quote errors in N-Triples location expectations. |
| test bug | major | Three scenarios expect logical names instead of the full mapped names in D66 problem details. |
| test bug | major | The date-filter scenario relies on a 1200 ms delay despite second-precision timestamps. |
| test bug | major | The fifth-upload scenario cannot deterministically test a per-instance limit through two backends. Step 45 SR-03 flagged it and the writer kept it. |
| test bug | major | The write-query scenario lacks its `queryWriteBefore` snapshot setup. |
| test bug | major | `OperationsContractTest` does not check the Spring MVC, nginx, and published-contract layers claimed by REUSE-07. |
| test bug | major | Sonar javascript:S2245 flags pseudo-random number use in `ui/tests/accessibility.mjs:17`. |
| spec gap | owner decision | Fifteen fuzz findings expose published-contract gaps. Existing D17, D38, D39, D52, D91, and D203 already cover the behavior, so these are not new R findings. |
| spec gap | owner decision | R-223 asks how D27 creator fallback and multiple creators can be tested with E1's fixed users. |
| spec gap | owner decision | R-224 asks whether the frozen CDM needs an updated delivery or a versioned mapping overlay under DATA-26 and DATA-29. |
| spec gap | owner decision | R-225 asks whether D185 waives security-event logging or only platform alerting. |
| spec gap | owner decision | R-226 asks whether UI identity configuration must be runtime configurable. |
| spec gap | owner decision | R-227 asks whether single Fuseki and Keycloak instances are accepted for this factory stack. |
| spec gap | owner decision | R-228 asks whether ARCH-22 registry registration is component or platform work. |
| spec gap | owner decision | R-229 asks whether CODE-55 covers Python and shell scripts. |
| spec gap | owner decision | R-230 asks whether OPS-37 requires a pipeline file when `stack.sh` and separate verification are used. |
| spec gap | owner decision | R-231 asks whether SOA-05 requires per-operation dependency details in the contract. |
| spec gap | existing questions | D3/D208 deprecation cascade, D117/D207 CDM points, and D95/D135 provisional status remain owner confirmations. They are not new findings. |
| environment | high third-party finding | Keycloak CVE-2026-91403 remains HIGH with no fixed package. D175 records the exception. |
| environment | platform deferred | D105, D164, and D185 defer log shipping, failed-token limiting, TLS, encryption at rest, and alerting. |
| environment | cause unknown | The repeated Keycloak full-scope-allowed deprecation warning needs configuration investigation. |
| environment | not measured | Q3 availability needs production monitoring under D191. |
| environment | input absent | Figma and its image were not supplied, so visual fidelity was not verified. |
| environment | scan limitation | Two raw-image-id Trivy attempts failed. The tagged backend scan succeeded. |

### Regressions

**0 passed, 0 failed, 0 not run, of 0 regression scenarios.**

- Failed REG ids: none.
- REG ids without a scenario: none.
- The register contained zero entries. `input/regressions/REGRESSIONS.md` was not supplied.

Candidate regression not yet in the register:

- **D12 external-reference warning, major.** Failing scenario: `An external reference gives a validation warning on creation and is not stored`. Right behavior: return 201 with one `validationWarnings` entry whose code is `externalReferenceSkipped` and whose location is `prefix 'ext' -> 'https://external.example/ns/'`. Later metadata reads must not return that warning. Current behavior returns an empty warning array.

## 7. New spec gaps

Numbering assumption: R-222 is the highest existing finding id in the input. New findings therefore start at R-223.

1. **R-223, D27 and E1:** Should E1 add a user without an email claim and a second administrator, or should the `preferred_username` fallback and version-1 creator rule be assigned explicitly to unit tests? Step 45 raised SR-18. The test writer rejected a suite change because E1 provides only one admin and all users have email claims.
2. **R-224, DATA-26 and DATA-29:** Must the build deliver an updated CDM versioned with the decided API, or is a versioned mapping overlay sufficient for a frozen CDM input? Should these MUST rules be not applicable to that overlay?
3. **R-225, OWT-A09, OWASP-10, CODE-20, and D185:** Does D185 defer only platform alerting, or does it also waive component logs for login failures, access denials, status changes, and administrative changes? If not waived, what events and fields are required?
4. **R-226, MACH-07 and NFR-11:** Must the UI Keycloak URL and realm redirect URIs be runtime configurable, or is build-time localhost configuration accepted for factory stacks?
5. **R-227, ARCH-07 and ARCH-19:** Are single Fuseki and Keycloak instances accepted single points of failure for this factory profile, or are replicas and HA guidance required?
6. **R-228, ARCH-22:** Is service-registry or catalogue registration a component deliverable or platform work?
7. **R-229, CODE-55:** Must every repository language have lint and format rules, including Python operations scripts and shell scripts, or should CODE-55 be narrowed?
8. **R-230, OPS-37 and D95:** Does a factory build using `stack.sh` need a pipeline file, or are the start script plus separately recorded `mvn verify`, UI checks, and scans sufficient?
9. **R-231, SOA-05:** Should each operation document its own dependency failure behavior in OpenAPI, or is the generic 503 response with D44 and D134 outside the contract accepted?

Existing questions such as D203 integer schemas, D38 search limits, D188 indexed paging, D191 availability, D124 base IRIs, and D176 receipt inspection are not repeated as new findings.

## 8. Compared with earlier runs

`RUN.json` names run13 as the primary comparison. Earlier counts are quoted here as they appear in `RUN.json`. They do not all include a passed, failed, not run breakdown, so they are not relabelled as passes.

| Run | Recorded result | Comparison |
|---|---|---|
| run13, 21 Nov 2026 | `551 of 552 cases`; Q1 missed once with list p95 347 ms; axe 0 violations; one build bug at D76, now D169 | The current suite is smaller and not directly comparable. Current D169 has **6 passed, 0 failed, 0 not run, of 6 scenarios**. Current independent Q1 is not measured. Current accessibility evidence has six routes with zero violations. |
| run12, 20 Nov 2026 | `466 of 470 cases`; Q1 list p95 280 ms; axe 0; two build bugs at D158 and D52/D76 and one test bug | Current D158 has **2 passed, 0 failed, 0 not run, of 2 scenarios**. Current D169 has **6 passed, 0 failed, 0 not run, of 6 scenarios**. D52 still has failing tags, but the current failures examined are test expectation errors rather than proof of the old build bug. |
| run11, 20 Nov 2026 | `547 of 549 cases` after API rerun; harness tag defect; Q1 met; axe 0; one build bug at D18 | Current D18 has **3 passed, 0 failed, 0 not run, of 3 scenarios**. The current store-down tag defect and verification omission show that harness tag and result-selection errors remain a risk. |
| Current ocmi1 | Step 70a: **184 passed, 12 failed, 9 not run, of 205**. All executed evidence: **186 passed, 16 failed, 3 not run, of 205** | One current scenario build bug is confirmed at D12. The final independent Q1 run is invalid. Fuzzing has 15 contract findings and no server error. Own scans have zero HIGH or CRITICAL findings, with one accepted Keycloak HIGH. |

## AI use

Added by the engine (pipeline/run.py), not by an agent. Classification provisional, to confirm against the AI@EC risk-level guidance.

- EU AI Act tier of the system built: minimal
- Data level fed to AI: 1 (Publicly available (PA))
- Providers: mistral-api (external-corporate), ollama-cloud (external-corporate)
- Models used by the agent steps: mistral/mistral-5-flash, ollama-cloud/deepseek-v4.1-flash:1214
- Confirmed by: Barry Nauta, 9 Dec 2026
- Last human eye: this report and the build are AI output until a person has checked them (CNECT condition 6).

© European Union 2026. Some content was created using OpenCode (models mistral/mistral-5-flash, ollama-cloud/deepseek-v4.1-flash:1214).

## Effort

Added by the engine (pipeline/effort.py), not by an agent. People log their own hours (`./factory effort`); the machine's time and cost come from RUN.json.

- People, specifications (shared by every run of the component): 0 h in 0 entries
- People, this run: 0 h in 0 entries
- Machine, this run: 5.2 h of step time, agent cost 9.22 USD
- Baseline without the factory: none in build.yaml (effort_baseline), so no ratio
- Note: nobody logged hours for this component; the people lines read 0 for that reason, not because nobody worked
