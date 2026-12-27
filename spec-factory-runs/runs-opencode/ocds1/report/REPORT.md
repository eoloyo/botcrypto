# Final report: vocabulary-manager, simpl-open-vocabulary-manager-ocds1

## 1. In short

The build is the Simpl-Open Vocabulary Manager: a Java 21 / Spring Boot 4.1.3 backend, a Vue 3 + Vite + TypeScript UI served by nginx, Apache Jena Fuseki 6.2.0 as the RDF store, and Keycloak 26.8.3 as identity provider. The black-box suite has 408 expanded scenarios: 335 live API, 7 live store-down, 62 UI and 4 other WIP.

The verification result is **325 passed, 72 failed, 11 not run, of 408**. The acceptance verdict is **NOT GOOD ENOUGH**. Two blocking checks fail: the fuzz `server_errors` check (9 server errors plus 25 other findings) and the `criteria` check (41 of 85 live criteria pass all their scenarios, against a minimum of 90 %). The `regressions` check is met only because the regression register is absent and there are 0 regression scenarios.

Most failures come from one UI proxy defect: after Keycloak login, the callback URL carries an encoded slash (`%2F`) in the `iss` query parameter, and nginx's D67 firewall rule rejects the whole request URI with 400. All 61 failing UI scenarios stop at login. On the API side, a fix round fixed 11 scenarios (10 API and 1 UI) but introduced two new failures and left 11 API failures. The load test never produced valid measurements: seeding stopped at 225 of 1000 vocabularies with a 500 after Fuseki returned 400 to an update.

## 2. Results

**Scenarios:** 325 passed, 72 failed, 11 not run, of 408.

Per feature (verification result files: API, UI, load; the separate store-down report is noted below):

| Feature | Passed | Failed | Not run | Total |
|---|---:|---:|---:|---:|
| External vocabulary registration, lookup, content and deletion | 59 | 1 | 0 | 60 |
| Decided scope and consumer visibility | 3 | 0 | 0 | 3 |
| Authentication, authorization, routing and HTTP negotiation | 102 | 7 | 1 | 110 |
| API behaviour when the vocabulary store is unavailable | 0 | 0 | 8 | 8 |
| Turtle syntax, semantic validation and validation warnings | 32 | 2 | 0 | 34 |
| Create and retrieve vocabularies through the API | 33 | 1 | 1 | 35 |
| Vocabulary lists, details, history, downloads and searches | 59 | 0 | 1 | 60 |
| Vocabulary versions and lifecycle transitions | 36 | 0 | 0 | 36 |
| Validation feedback, publication and access control in the UI | 1 | 22 | 0 | 23 |
| Vocabulary list, details, forms and status changes in the UI | 0 | 39 | 0 | 39 |

Per kind:

| Kind | Passed | Failed | Not run | Total |
|---|---:|---:|---:|---:|
| Live API | 324 | 11 | 0 | 335 |
| UI | 1 | 61 | 0 | 62 |
| Store-down (as counted by verification) | 0 | 0 | 7 | 7 |
| Other WIP | 0 | 0 | 4 | 4 |

The standalone `tests/work/reports/store-down.json` reports 7 passed, 0 failed, 0 not run, of 7, but `verification.json` did not include that file in its result files, so those 7 are the 7 store-down "not run" scenarios above.

Per tag kind:

| Tag | Passed | Failed | Not run | Total |
|---|---:|---:|---:|---:|
| `negative` | 216 | 9 | 0 | 225 |
| `ui` | 1 | 61 | 0 | 62 |
| `a11y` | 0 | 6 | 0 | 6 |
| `API-45` | 216 | 9 | 0 | 225 |
| `API-46` | 82 | 2 | 0 | 84 |
| `BLG-err-problem` | 216 | 9 | 0 | 225 |
| `NFR-04` | 50 | 2 | 0 | 52 |
| `NFR-10` | 0 | 6 | 0 | 6 |
| `Q2` | 50 | 2 | 0 | 52 |
| `Q6` | 0 | 6 | 0 | 6 |

**Criteria:** 85 live. 85 have a scenario (100 %), 41 pass all their scenarios (48 %), 43 have at least one failing scenario, 1 (`SIMPL-18162/AC4`) has only a skipped WIP scenario, and 0 have nothing.

**Decisions:** 224. 163 have a scenario (73 %), 82 pass all their scenarios (37 %), 72 have at least one failing scenario, and 61 have no scenario.

**Rules tested:** 12, with failures in `API-45`, `API-46`, `BLG-err-problem` and `NFR-04`; `NFR-10` and `Q6` fail all 6 scenarios.

## 3. Failures

### Failing scenarios

The 72 failed scenarios are 11 API failures and 61 UI failures.

API failures:

1. **External registration and removal change only later reference warnings** (D12, D41, D42): the setup step `Given an external vocabulary "E" with namespace ...` sends a one-character name `E`, omits `vocabularyFile` and sends a namespace that is not a valid absolute URI. The build returns 400 with schema violations for `vocabularyFile`, `name` and `namespaceUri`. Cause: **test bug**. The published `CreateExternalVocabularyPayload` requires `vocabularyFile`, and D37/D56 require name length 3 to 64 and pattern `^[A-Z][a-zA-Z0-9]*$`. The code writer said "not a build bug" and the scenario was kept.
2. **A known undeclared method gets 405 and Allow before authentication -- @1.3** (D67, D126, D139, D48): sends `HEAD /vocabularies` without a token. The status and headers are correct, but the step tries to parse a JSON problem body from the HEAD response and gets an empty string. Cause: **test bug**. A HEAD response has no body; the build now correctly returns status 405, `Allow` and problem content type with `Content-Length: 0`.
3. **HEAD and OPTIONS on an unknown path follow unknown-path authentication -- @1.1** (D67, D172, D48): same HEAD body parse failure, status 401.
4. **HEAD and OPTIONS on an unknown path follow unknown-path authentication -- @1.2**: same, status 404.
5. **HEAD and OPTIONS get 405 on other declared paths -- @1.1** (D67, D126, D139, D48): same HEAD body parse failure, status 405.
6. **HEAD and OPTIONS get 405 on other declared paths -- @1.3**: same, status 405.
7. **HEAD and OPTIONS get 405 on other declared paths -- @1.5**: same, status 405.
8. **HEAD and OPTIONS get 405 on other declared paths -- @1.7**: same, status 405.
9. **S2 rejects a resource for a datatype property** (D9, D65, D181, D48): the returned location is `statement '<...s> <...p> <...o>>'`, with a double closing angle bracket. Cause: **build bug**, introduced by the fix round when N-Triples formatting was added. The fix wrapped the object IRI in angle brackets and then added the N-Triples closing bracket again. This scenario passed before the fix.
10. **A validation report above 1000 issues is truncated in file order** (Q2, NFR-04, D9, D125, D48): the response has 1000 issues and `truncated: true`, but `s999` is missing. The build collects duplicate-label errors in a `HashMap` and then takes the first 1000 in hash order, not file order. Cause: **build bug**. This scenario failed before the fix as well; the fix changed the location text but not the ordering.
11. **A vocabulary file at exactly 5 MB is accepted** (Q2, NFR-04, D15, D76, D169, D71): the request took 36.99 seconds, over the 30 second budget of D71. Cause: **environment/timing** (the scenario passed before the fix and the fix did not change upload handling), with a caveat that D71/Q1 has no valid load measurement this run. This scenario passed before the fix.

UI failures (61 scenarios, all at the login step `Given a Governance Authority user is logged in to the UI as ...`):

Cause for all 61: **build bug, blocker**. After the earlier 403 was fixed by making the UI dist files readable, the browser is redirected back from Keycloak to the UI with `?code=...&state=...&iss=http%3A%2F%2Flocalhost%3A18193%2Frealms%2Fsimpl`. The nginx `$bad_request` map applies `%2f` to the whole `$request_uri`, including the query string, and returns 400 `{"type":"urn:problem-type:belgif:badRequest", ..., "detail":"The request is not valid."}` instead of the SPA. The only UI scenario that passed is **An anonymous user is prompted to authenticate**, which only checks the redirect to Keycloak.

The 61 failing scenarios are:

- Validation feedback, publication and access control in the UI (22): **File upload runs the decided browser syntax check**, **Creation submit runs server semantic validation after browser syntax passes**, **New version submit runs server semantic validation**, **Valid browser and server validation allow the flow to continue**, **Browser syntax errors show their line and disable Submit**, **Structure errors are listed with locations in the validation report**, **Multiple semantic errors appear together in one report**, **Blocking validation errors prevent completion until they are resolved**, **Semantic validation starts only after syntax validation passes**, **Successful semantic validation publishes the vocabulary**, **Semantic failure produces a structured report**, **Creation warnings identify the deprecated version and latest ACTIVE version**, **A valid new vocabulary becomes ACTIVE without a manual publication action**, **Successful validation allows the UI flow to complete without errors**, **Validation errors show nature and location and block completion**, **Validation regions announce singular and plural counts once**, **Field errors do not move the Submit button away from the pointer**, **An administrator can access create, update and status actions**, **Restricted actions are hidden and direct form navigation shows authorization feedback**, **A deprecated version warns and links the whole latest ACTIVE version text**, **A deprecated version warns without a link when no ACTIVE version exists**, **A version of a DEPRECATED vocabulary never recommends another version**.
- Vocabulary list, details, forms and status changes in the UI (39): all scenarios in this feature, including **The Vocabulary list shows the decided columns and row actions**, **Vocabulary details handles missing history and other load errors differently**, **The create form has required fields but no version or change log field**, **The External vocabularies screen supports registration, download and removal**, and the six **Main pages have no axe violations and every action is keyboard reachable -- @1.1 to @1.6** scenarios, **The UI sends the decided Content-Security-Policy**, **A duplicate name alert shows the API detail and keeps the create form values**, and **An identical version alert shows the API detail and keeps the new version form values**.

### Fuzz findings

`fuzz-summary.md`: 20 operations, 34 failed checks, 9 explained by a decision, 25 findings, 9 server errors.

Build bug (9 findings, all the same defect): `ST121 Server error on Accept header` returns 500 on:
- `POST /external-vocabularies/content`
- `POST /external-vocabulary/searches`
- `GET /content/{vocabularyName}`
- `GET /health`
- `GET /external-vocabularies/{name}`
- `GET /vocabularies/{vocabularyName}`
- `PATCH /vocabularies/{vocabularyName}`
- `GET /external-vocabularies/{name}/content`
- `DELETE /external-vocabularies/{name}`

Cause: `Accept: ;` triggers `ArrayIndexOutOfBoundsException: Index 0 out of bounds for length 0` in `PreDispatchFilter.acceptAcceptable` line 270, which is caught and turned into 500. D63/D170 require 406 for an unacceptable Accept; malformed Accept should be 400 or 406, never 5xx. No API scenario sends a malformed Accept header, so this is a gap in both build and suite.

Contract problem in the OpenAPI (13 findings):
- `ST202 Schema-valid request rejected` with 415 on `POST /external-vocabularies`, `POST /vocabularies` and `POST /vocabularies/{vocabularyName}/versions` (3 findings). Schemathesis sends a `vocabularyFile` part with media type `application/octet-stream`; the build correctly enforces `text/turtle` per D15/D116/D9. The published OpenAPI does not constrain the part media type; D79/D116 say the decided contract has it in `docs/openapi-decided.yaml`, not in the input OpenAPI.
- `ST103 Undocumented status code` 401 on 5 operations plus 3 Stateful cases (8 findings). The input OpenAPI has no security requirement and no 401 responses on these operations; D17/D79 require 401. This is a contract gap in the published OpenAPI and also a missing `fuzz-known.yaml` entry for D17/D79.
- `ST202 Schema-valid request rejected` 400 `Unknown property ...` on `POST /external-vocabularies/content` and `PATCH /vocabularies/{vocabularyName}` (2 findings). The OpenAPI schemas do not say `additionalProperties: false`; D52 says unknown properties are rejected anyway. This is primarily a decision the fuzz list misses (D52), arising from a contract gap.

Decision the fuzz list misses (3 findings):
- `ST201 Schema-violating request accepted` with 413 on `POST /external-vocabularies`, `POST /vocabularies` and `POST /vocabularies/{vocabularyName}/versions`. A body over 6 MB gets 413 before shape validation, as D110/D150/D169 require. The fuzz list does not carry D110/D150.

The 9 explained findings in `fuzz-summary.md` are D91, D49 (twice), D22 (three times), D19, D49 (PATCH version) and D38.

### Runtime errors

`runtime-errors.md`: 13,501 log lines read; windows api, ui and fuzz were fully read (`partly_read: []`, `not_read: []`). 9 errors, 0 repeated warnings.

Each of the 9 errors is one occurrence in the fuzz window, all caused by the malformed `Accept: ;` request above:

- `DELETE /v1/external-vocabularies/Vm02b8cb811093E1`: `PreDispatchFilter: Unexpected request failure`. Fuzz ST121, build bug, candidate regression.
- `GET /v1/content/A00`: same. Fuzz ST121, build bug, candidate regression.
- `GET /v1/external-vocabularies/DublinCoreTerms/content`: same.
- `GET /v1/external-vocabularies/Vm016929af7003E`: same.
- `GET /v1/health`: same.
- `GET /v1/vocabularies/HealthcareVocabulary`: same.
- `PATCH /v1/vocabularies/HealthcareVocabulary`: same.
- `POST /v1/external-vocabularies/content`: same.
- `POST /v1/external-vocabulary/searches`: same.

The stack trace in the backend log is `java.lang.ArrayIndexOutOfBoundsException` at `PreDispatchFilter.acceptAcceptable(PreDispatchFilter.java:270)`. These are not tests on purpose; they are the fuzz server errors that make the blocking `server_errors` check fail.

Repeated warnings: none (0).

## 4. Traceability

- Live criteria with a passing scenario: 41 of 85 (48 %).
- Live criteria with a scenario at all: 85 of 85 (100 %).
- Live criteria with code according to the build's `TRACEABILITY.md`: the build document is grouped by decisions, not by criterion id; every decision group it lists names implementation files, so on its own account it covers all 85 criteria (85 of 85, 100 %), but it has no criterion-level rows and cannot be audited per criterion. It maps D1-D14, D15/D76/D169, D16-D18, D21-D23/D50/D78/D85, D35-D36/D64, D44/D82/D92/D103/D157, D48/D55/D114/D122/D158/D178, D67/D126/D139/D166/D172, D79/D87/D93/D95/D97, D80/D173, D83/D89/D107/D156/D176, D100/D101/D141/D159/D163/D177/D209/D210 and Q1-Q6.
- Criteria with nothing: 0. Every criterion has a scenario. 44 criteria do not have all scenarios passing (43 have a failing scenario, and `SIMPL-18162/AC4` has only a skipped WIP scenario).

## 5. Quality of the build

### Quality targets (Q1 to Q6)

| Target | Target value | Measured value | Verdict |
|---|---|---|---|
| Q1 response time and throughput | Reads p95 <= 300 ms; writes p95 <= 3 s (5 MB <= 30 s); 20 reads/s and 1 write/s with >= 95 % achieved and no errors | `load.json`: 0 requests on every operation, p95 null, achieved rates 0.0, all operations `not_met`; seed failed at 225 of 1000 vocabularies with a 500 after Fuseki returned 400 (`a fault occurred in an unsafe memory access operation`) on `/vocabulary/update`; the 5 MB scenario took 36.99 s against 30 s | NOT MET and not validly measured (NFR-13) |
| Q2 Limits | Each limit of D15, D22, D37, D38, D56, D71, D76 enforced and tested at the limit and above | 50 Q2/NFR-04 scenarios passed, 2 failed (5 MB time budget and > 1000 issue order); above-limit cases passed | Partly met; 2 failures |
| Q3 Availability and recovery | Availability 99.5 % in office hours; RTO 30 min; RPO 24 h; daily backup outside host; restore never empties the store; round trip tested every build | Availability not measured (D191); build log records a backup/restore round trip with marker data; 70c finds backup reads a live store and restore checks file count, not dataset contents (NFR-06 partly) | Availability not measured; recovery partly met |
| Q4 Design load and scaling | 1000 vocabularies, 20 versions each, 20 users, 10 consuming services, files up to 5 MB, two backends (D82/D102/D189) | Seed failed at 225 vocabularies (about 4,500 versions); load never reached the throughput phase; one backend in the running stack | NOT MET |
| Q5 Maintainability | Backend line coverage >= 80 %, branch >= 60 %; 0 HIGH/CRITICAL in own images and dependencies; reference check at most one store query per upload | JaCoCo: line 93.9 % (2708/2884), branch 79.1 % (1252/1583), method 94.6 % (387/409); 46 backend tests; 13 UI Vitest tests; own dependencies 0 HIGH/0 CRITICAL; backend image 2 HIGH/0 CRITICAL accepted per D175; UI image 0/0; 70c says reference lookup has LIMIT 5000 and an unbounded subquery (NFR-05 not met); mutation score not measured (no PIT) | Coverage targets met; own scan target met with 2 HIGH accepted per D175; reference bound disputed; mutation not measured |
| Q6 Accessibility | WCAG 2.1 AA, no axe violations on list, details and both forms; every action keyboard reachable | Axe not run because the UI never loaded; `ui-accessibility.json` not produced; 6 of 6 `a11y`/`Q6` scenarios failed at login | NOT MET / not measured |

Factory checks: `coverage` not measured (`no quality.line_coverage_min`), `stack` not measured (`no technology_stack`), `interfaces` not checked (no WireMock, no neighbour contract), `size` reported only (6715 own lines in 63 files, 79.0 lines per criterion, no target), `runtime_errors` not met (9 errors), `unstable` met (0), `security` met as observed (Semgrep 2, 0 new).

### Reuse

`REUSE.md` lists Fuseki 6.2.0, Jena ARQ/RIOT, Keycloak 26.8.3, Temurin 21, Spring Boot 4.1.3, Nimbus 10.11, Resilience4j 2.4.0, Logback/Logstash, Vue 3/Vite 6/TypeScript 5, PrimeVue 4 unstyled, Tailwind 3, N3.js, nginx 1.31.11, JUnit/Mockito/Vitest/Playwright/Jena SHACL/JaCoCo/Spotless/ESLint/Prettier/Trivy. It gives reasons for 15 own components over about 100 lines (D93).

70c verdicts on `REUSE-` rules: REUSE-01 not met, REUSE-02 not met, REUSE-03 partly, REUSE-04 met, REUSE-05 partly, REUSE-06 partly, REUSE-07 not met, REUSE-09 met.

Main 70c findings: the UI implements OIDC login, PKCE, JWT decoding and refresh itself (`auth.ts`), the backend hand-writes Turtle scanners, N-Triples output, percent decoding and JSON string building, and `REUSE.md` omits catalogue decisions for OpenBao, messaging, object storage, connector, `simpl-http-client` and participant shared code named in E6. `REUSE.md` deviations are D105 (CODE-21, CODE-52, SEC-11), D108 over D94, D48 over API-46 and D193 over D83. 70c disagrees with the build's acceptance of `auth.ts` ("avoiding a package does not satisfy REUSE-01") and with the omitted catalogue rows.

### Main 70c findings and disagreements

70c totals over 160 reviewed rules: MUST 13 met, 11 partly, 29 not met, 5 not applicable; SHOULD 46 met, 17 partly, 26 not met, 13 not applicable; total 59 met, 28 partly, 55 not met, 18 not applicable.

The five most important 70c findings: the security baseline is not met (plain HTTP, no encryption at rest, default store passwords, Keycloak allows every web origin, missing outgoing credential fallback); custom code replaces required reuse; resource use is not consistently bounded (UI loads all versions, reference lookup limit 5000 and unbounded subquery, response buffering, claimed indexes absent); contract, model and implementation disagree (decided OpenAPI omits limits and fields, search paging contradicts runtime, CDM/glossary stale); security operations and recovery evidence are insufficient (no threat model, no security-event logging, raw request URIs can enter logs, backup/restore evidence weak, load unmeasured).

Disagreements with the build documents: `QUALITY.md` calls Q1-Q6 measured when Q1/Q4/Q6 are not and reports stale JaCoCo raw counts (CSV has 2708/2884 lines and 1252/1583 branches against the documented 2689/2867 and 1242/1571); `DEVIATIONS.md` omits the MUST deviations for D164 (OWT-A07), D185 (OWT-A04, API-25, ARCH-17, OWT-A07, OWT-A09), D135 (CODE-11), D45 (ARCH-27) and the credential fallback (SEC-X01); `SECURITY-SCAN.md` says nginx logs only method/path/status/bytes/referrer/user agent while `nginx-main.conf` also logs `remote_addr`, `remote_user`, time and the full request; `DEVIATIONS.md` says JSON lines carry the token subject but 70c found no subject or user id in MDC; `QUALITY.md` relies on withdrawn D81.

### Own test coverage and mutation score

- Backend own tests: 46 tests passed, JaCoCo line 93.9 % (2708/2884), branch 79.1 % (1252/1583), method 94.6 % (387/409).
- UI own tests: 5 view test files, 13 Vitest tests passed; ESLint, Prettier and build passed.
- Factory coverage check: not measured because `quality.line_coverage_min` is absent.
- Mutation score: not measured (no PIT configuration in this sandbox).

### Deviations from the rules

Recorded in `DEVIATIONS.md`: D48/API-46 (belgif types for 400/404/500/503, simpl types for 401/403/409/413/415); D105/CODE-21, CODE-52, SEC-11 (Logback instead of Simpl LogWrapper); D108/D94 (Nimbus JWKSet instead of Spring key source); D193/D83 (Fuseki compaction not limited to one user); D208/D3; D123 (CSP values); D158/D122 (own error valve and nginx problem errors); D79 (openapi-decided.yaml not the input contract); D133 (routing table); D91 (32-bit integers); D110/D150; D169; D175 (third-party image findings); D96.

70c adds open MUST deviations not recorded in `DEVIATIONS.md`: OWT-A04, OWT-A07, OWT-A09, API-25, ARCH-17 (covered by D185/D164 but not recorded), OWT-A09, SEC-X01 (credential fallback), CODE-11 (D135), ARCH-27 (D45).

### Scan results

`scan-summary.md`, Trivy HIGH and CRITICAL per target:

| Target | CRITICAL | HIGH |
|---|---:|---:|
| `74833bbf3967` (Fuseki image also listed under `secoresearch-fuseki`) | 30 | 80 |
| `d4b6ba7b426d` (Keycloak image also listed under `quay.io-keycloak-keycloak`) | 0 | 12 |
| `deps` | 0 | 0 |
| `quay.io-keycloak-keycloak` | 0 | 12 |
| `secoresearch-fuseki` | 30 | 80 |
| `vocabulary-manager-backend-local` | 0 | 2 |
| `vocabulary-manager-ui-local` | 0 | 0 |

Not scanned: `37d6fb5574e2` and `9b12fd823a0b` (Trivy failed on the image reference with an unauthorized manifest pull).

Set against `SECURITY-SCAN.md`: it says own Maven dependencies 0/0 (matches `deps`), UI image 0/0 (matches), backend image 2 HIGH / 0 CRITICAL for Ubuntu shadow-utils CVE-2026-150246 listed per D175 (matches `vocabulary-manager-backend-local`), Keycloak 0 CRITICAL and HIGH in base OS packages (matches 0/12). But for Fuseki it says "no CRITICAL found in the OS scan" while the independent scan finds **30 CRITICAL and 80 HIGH** in `secoresearch/fuseki`. That claim is wrong and the CRITICAL findings are not listed or accepted. D175 only says a CRITICAL in a third-party image with a fixed version must be fixed by upgrading; the build did not do so for Fuseki.

Semgrep: 2 findings, both present before and after the fix round, 0 new: ERROR `missing-user-entrypoint` in `ui/Dockerfile:16` (container runs as root because no `USER`), WARNING `request-host-used` in `ui/nginx.conf:52`. gitleaks and Opengrep were not run. Sonar not run (SonarQube did not come up within 420 s).

## 6. Technology stack, stability, acceptance, known issues, regressions

### Technology stack

`report/stack.md`: **No `technology_stack` in build.yaml or project.yaml: not checked.** The project's `project.yaml` has no `technology_stack` key, although `guidelines/technology-stack-schema-manager.yaml` exists. Against the build profile the running stack matches: Java 21 and Spring Boot 4.1.3 (profile allows 4.1.2 or a newer 4.x patch), Fuseki 6.2.0 (E3), Keycloak 26.8.3 (E1), Vue 3 + Vite 6 + TypeScript 5 + PrimeVue 4 unstyled + TailwindCSS 3 (E6, D167). The stack check is observed, not blocking, in `acceptance.md`.

### Stability

`verification.md` reports **0 unstable scenarios** (no result changed in the second run). There are no unstable scenario names to list.

### Acceptance

Verdict of `acceptance.md` as it stands: **NOT GOOD ENOUGH**. Made by: factory alone (no hand fix recorded).

| Check | Blocking | Result | Detail |
|---|---|---|---|
| regressions | yes | met | 0 of 0 regression scenarios passed |
| server_errors | yes | NOT MET | 9 server errors, 25 other fuzz findings |
| criteria | yes | NOT MET | 41 of 85 live criteria with a scenario pass all their scenarios (48.2 %, minimum 90 %); 0 live criteria have no scenario |
| stack | observed | not measured | technology stack: not checked (no technology_stack in project.yaml: not checked) |
| coverage | observed | not measured | own line coverage: not checked (no quality.line_coverage_min: not checked) |
| interfaces | observed | not measured | interfaces: not checked (not checked: no WireMock mappings, no stub journal read (0 tried) and no neighbour contract in the input) |
| size | observed | not measured | size: not checked (6715 own lines, 85 criteria, 79.0 lines per criterion (no target: not checked, reported only)) |
| runtime_errors | observed | NOT MET | runtime errors: 9 different errors (9 log lines) and 0 repeated warnings in the service logs during api, ui, fuzz (report/runtime-errors.md) |
| unstable | observed | met | 0 unstable scenarios |
| security | observed | met | Semgrep 2 (ERROR 1, WARNING 1); gitleaks not run; Opengrep not run; 0 new since the start of the cycle |

Observed checks not met: `runtime_errors`.

No "cannot verify" line or reason is present in `acceptance.md` (`cannot_verify.reasons` is empty).

Definition of Done table: criteria NOT MET; regressions met; fuzzing causes no server error NOT MET; no critical or high vulnerability left met on the observed security check (though 70c finds the security baseline not met and Fuseki has 30 CRITICAL); static analysis not checked by SAIL; unit test coverage not measured; stack not measured; NFR, known bugs, documentation, product-owner acceptance and check-in are "to confirm".

### Known issues

**Build bugs** (with severity):

- **Blocker: all 61 UI scenarios in the two UI features fail at login** (see section 3). Cause: nginx `$bad_request` blocks `%2F` in the Keycloak callback `iss` query parameter. Right behaviour: the path firewall must not reject valid query values; the UI must load after login.
- **Major: S2 rejects a resource for a datatype property** returns `statement '<s> <p> <o>>'` with a double closing bracket. Right behaviour per D181: single angle brackets, N-Triples `statement '<s> <p> <o>'`.
- **Major: A validation report above 1000 issues is truncated in file order** does not preserve file order (`HashMap` order). Right behaviour per D125: first 1000 issues in file order, `s0` through `s999`, `s1010` absent, `truncated: true`.
- **Major: malformed Accept header returns 500** on 9 operations (the 9 fuzz server errors), `ArrayIndexOutOfBoundsException` in `PreDispatchFilter.acceptAcceptable` line 270. Right behaviour: 400 or 406 problem+json, never 5xx (D63/D170, with the exact code an open question).
- **Major: load seed fails with 500 at 225 of 1000 vocabularies**. Fuseki returns 400 `a fault occurred in an unsafe memory access operation` to concurrent `/vocabulary/update`; the backend maps the store 400 to 500. Right behaviour: seed 1000 vocabularies with 20 versions each under the D99 shape and map or retry store failures correctly.
- **Major: Fuseki image has 30 CRITICAL and 80 HIGH findings** and `SECURITY-SCAN.md` wrongly reports no CRITICAL in the OS scan. Right behaviour: upgrade the Fuseki image or list and accept the CRITICAL findings with a reason as D175 requires.

**Test bugs:**

- **External registration and removal change only later reference warnings**: the setup step sends an invalid name `E`, omits `vocabularyFile` and sends a non-absolute namespace. Right fix: use a valid D37/D56 name and namespace and send `vocabularyFile`, or do not require an external registration without a file.
- **Seven HEAD scenarios** (`A known undeclared method gets 405 and Allow before authentication -- @1.3`, `HEAD and OPTIONS on an unknown path follow unknown-path authentication -- @1.1` and `@1.2`, `HEAD and OPTIONS get 405 on other declared paths -- @1.1`, `@1.3`, `@1.5`, `@1.7`): the step parses a JSON body from a HEAD response. Right fix: check status, `Allow` and headers only on HEAD; do not require a body.

**Spec gaps:**

- None of the 72 failed scenarios is caused by a spec gap as such. The malformed Accept 500 is a build bug whose correct status (400 or 406) is undecided; that question is listed in section 7. The UI login failure is a build misapplication of D67 (the firewall is defined for the path, not the query). The > 1000 file order is fixed by D125 but D9/D65 do not define the semantic issue order, already raised by step 45.

**Environment:**

- **A vocabulary file at exactly 5 MB is accepted** took 36.99 s against the 30 s budget (passed before the fix round, no upload code changed). Treated as timing/environment variance, but D71 is not independently confirmed because the load test did not run.

### Regressions

From verification: **0 passed, 0 failed, 0 not run, of 0 regression scenarios**. The regression register `input/regressions/REGRESSIONS.md` was not supplied. Every REG id that failed: none (no register). Every REG id without a scenario: none (no register). Step 45 flagged SR-30 (no `@regression` or `REG-` tags); the test writer rejected it because D1 limits the inventory to supplied stories and decisions and no register was in the frozen input.

Build bugs not in the register, as candidate regressions (the register is empty, so all build bugs in section 3 are candidates):

- **S2 rejects a resource for a datatype property** (failing scenario): right behaviour is the location `statement '<subject> <predicate> <object>'` with single angle brackets (D181).
- **A validation report above 1000 issues is truncated in file order** (failing scenario): right behaviour is the first 1000 issues in file order, `s0` to `s999` (D125).
- **The 61 UI login failures** (failing scenarios): right behaviour is that the Keycloak callback with `iss=http%3A%2F%2F...` reaches the SPA and the list loads.
- **The 9 malformed Accept 500 errors** (fuzz and runtime): right behaviour is 400 or 406 problem+json, not 500.
- Also from the load run, not a failed scenario: **load seed 500 at 225 vocabularies** (store 400 on concurrent update). Right behaviour is a completed seed of 1000 vocabularies by 20 versions and correct store error handling.
- The **5 MB 37 s** result is a candidate performance regression only if it repeats; it passed before the fix round and is treated as timing until measured again.

### Fix round

`FIX-ROUND.md`: 83 failed before the fix (21 API and 62 UI), 72 after (11 API and 61 UI), so 11 scenarios were fixed (10 API and 1 UI: the anonymous login scenario). It left 72 failed: the 61 UI scenarios still fail after the 403 was replaced by the 400 callback rejection, the 7 HEAD scenarios fail because the suite parses a HEAD body, the external registration scenario is a test bug, the S2 and > 1000 order defects remain, and the 5 MB scenario misses the time budget. The fix **broke two scenarios that passed before**: **S2 rejects a resource for a datatype property** (double angle bracket) and **A vocabulary file at exactly 5 MB is accepted** (37 s against 30 s). The code writer also fixed the HEAD responses by sending `Content-Length: 0` and no body, which was correct HTTP behaviour but exposed the test's body parsing.

## 7. New spec gaps

These questions are for the owners. They were not raised by steps 20 to 30 and go back to step 30 as new findings.

1. **R-223: malformed Accept header.** D63 fixes 406 for an unacceptable Accept, but not the result for a syntactically invalid Accept such as `Accept: ;`. Should the service return 400 `belgif:badRequest` with no issues, or 406 `simpl:notAcceptable`? The build currently crashes with 500.
2. **R-224: scope of the D67 firewall.** D67 refuses "a path the firewall refuses (encoded slash, control character)". Does that rule apply only to the path, or also to percent-encoded values in the query string? Applying it to the whole request URI rejects Keycloak's `iss` callback parameter (`%2F`) and blocks all UI logins.
3. **R-225: problem body on HEAD errors.** D48 and API-45 require problem+json error bodies, but HTTP forbids a body on a HEAD response. Confirm that HEAD error responses are checked for status, `Allow` and headers only, with `Content-Length: 0` and no body (D126/D172).
4. **R-226: external registration payload.** Do D41 and D56 require `vocabularyFile` on `POST /external-vocabularies`, as the published OpenAPI payload does? The failing scenario registers an external vocabulary with name, namespace and file omitted. Confirm that registration without a file is not supported, so the scenario and contract agree.
5. **R-227: decided contract changes and the fuzz list in the published OpenAPI.** D79 says the owners should put the decided differences in the next contract version and that fuzzing treats them as expected in `fuzz-known.yaml`. The input OpenAPI still lacks 401/403, `text/turtle` on `vocabularyFile`, `additionalProperties: false`, and 413 before shape. Will the owners publish a new contract version, and should `fuzz-known.yaml` carry D17/D79, D52, D110/D150 and D116 until then? These account for the 13 contract findings and 3 decision-miss findings.
6. **R-228: file order of semantic issues (already raised by step 45 question 4, still open).** D125 says the first 1000 issues are taken in file order, but D9 and D65 do not define the order of semantic issues. Confirm that document order of the offending statements is required for all semantic checks, including duplicate preferred labels.
7. **R-229: seed parallelism and D99.** D92 allows four concurrent uploads and D99 seeds 1000 vocabularies with 20 versions. Is the seed's four-worker parallelism part of the tested profile, and should the build tolerate four concurrent writes to Fuseki (store returned 400 `a fault occurred in an unsafe memory access operation` at 225 vocabularies)? This determines whether the load failure is a build defect or an environment limit.

## 8. Compared with earlier runs

`RUN.json` names earlier runs for the same component. Run 13 (21 Nov 2026) had 551 of 552 cases, Q1 missed once (list p95 347 ms), axe 0 violations and 1 build bug (D76 multipart limit, now D169). Run 12 (20 Nov 2026) had 466 of 470 cases, Q1 met (list p95 280 ms), axe 0 violations, 2 build bugs and 1 test bug. Run 11 (20 Nov 2026) had 547 of 549 cases after the API rerun, Q1 met, axe 0 violations, 1 build bug (D18). Run 10 (20 Nov 2026) had 527 of 530 cases, two backends and 3 build bugs. Run 9 (19 Nov 2026) had 476 of 479 cases, Q1 met at the D99 load and 2 UI failures (D100, D101 now). Run 8 (19 Nov 2026) had 463 of 465 cases, 1 UI failure and Q1 throughput missed; runs 7 and 6 were 420 of 424 and 428 of 432; run 5 was 463 of 468 with 0 CRITICAL in own targets; run 4 had 379 of 386 with Trivy 17 CRITICAL; run 1 had 74 of 74 API and 22 of 22 UI scenarios of its own suite.

This run is **325 passed, 72 failed, 11 not run, of 408**, far below runs 8 to 13. The main differences are: the 61 UI scenarios blocked by the nginx callback defect, the 9 fuzz server errors on malformed Accept, Q1 not measured because the D99 seed failed at 225 vocabularies, axe not run because the UI never loaded, and a regression in this run's fix round (double bracket in S2 locations) plus a Fuseki image with 30 CRITICAL findings that `SECURITY-SCAN.md` reports as having none. The engine here is `ad80266`; run 12 used engine `1c52cf3`.

## AI use

Added by the engine (pipeline/run.py), not by an agent. Classification provisional, to confirm against the AI@EC risk-level guidance.

- EU AI Act tier of the system built: minimal
- Data level fed to AI: 1 (Publicly available (PA))
- Providers: ollama-cloud (external-corporate), mistral-api (external-corporate)
- Models used by the agent steps: mistral/mistral-5-flash, ollama-cloud/deepseek-v4.1-flash:1214
- Confirmed by: Barry Nauta, 9 Dec 2026
- Last human eye: this report and the build are AI output until a person has checked them (CNECT condition 6).

© European Union 2026. Some content was created using OpenCode (models mistral/mistral-5-flash, ollama-cloud/deepseek-v4.1-flash:1214).

## Effort

Added by the engine (pipeline/effort.py), not by an agent. People log their own hours (`./factory effort`); the machine's time and cost come from RUN.json.

- People, specifications (shared by every run of the component): 0 h in 0 entries
- People, this run: 0 h in 0 entries
- Machine, this run: 2.2 h of step time, agent cost 3.85 USD
- Baseline without the factory: none in build.yaml (effort_baseline), so no ratio
- Note: nobody logged hours for this component; the people lines read 0 for that reason, not because nobody worked
