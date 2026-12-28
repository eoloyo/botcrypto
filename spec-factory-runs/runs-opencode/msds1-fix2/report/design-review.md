# Design review

Scope: all 159 rules of `input/rules.json` whose `check` is `review` and whose `steps` contain 70, checked against `work/` (backend, UI, compose, Dockerfiles, ops scripts, docs). `DEVIATIONS.md`, `REUSE.md` and `QUALITY.md` were read only after the verdicts were formed. I did not run the stack or change files.

## 1. In short

Rules reviewed: 159. Verdicts: met 116, partly 20, not met 8, not applicable 15.
By level: MUST 58 total: 46 met, 5 partly, 2 not met, 5 not applicable. SHOULD 101 total: 70 met, 15 partly, 6 not met, 10 not applicable.

Five most important findings:

1. **CODE-11 (MUST) is not met**: service classes inject concrete collaborators (`VocabularyService` builds `TurtleValidator` with `new` at VocabularyService.java:56, depends on concrete `VocabularyStore`). The build records this (D135 in DEVIATIONS.md), so it is declared, but the rule level is MUST and the file calls it provisional.
2. **SEC-X01 (MUST) is partly met**: no credential is reused across channels, but the rule also demands that a missing outgoing credential stops the component at start-up. `application.yaml:53-55` defaults the store passwords to an empty string; the backend starts and only fails at request time.
3. **DEVIATIONS.md is incomplete**: it claims to list "every rule ... that this build does not follow", but CODE-33, CODE-44, CODE-45, ARCH-07, ARCH-19, ARCH-22, NFR-11 and UX-01 are missing entries.
4. **QUALITY.md contains a wrong figure**: it states the store runs at "2 CPU and 2 GB" (QUALITY.md:180), while `compose.yaml:31-32` defaults `STORE_MEMORY` to 4g and `stack.sh` writes 4g. The code is fine; the quality report is inaccurate.
5. **No single point of failure is not fully avoided** (ARCH-07 SHOULD, ARCH-19 MUST partly): the backend scales to two, but the store runs one Fuseki container on a local compose volume, and availability is not measured (declared in QUALITY.md).

## 2. Verdicts

### DDD (2 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| DDD-03 | MUST | met | `docs/glossary.md`: term, definition, CDM class, API name and retired synonyms per term; covers all CDM classes and exposed schemas |
| DDD-14 | MUST | met | No EDC or Schema Manager terms in the API; store-row to API translation sits in `service/ResponseMapper.java` and `api/Dtos.java` only |

### MACH (6 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| MACH-01 | SHOULD | met | Own images per service (`stack.sh images`); backend scales with `--scale backend` without touching others (arch doc lines 47-50) |
| MACH-02 | MUST | met | Backend talks to Fuseki with SPARQL over HTTP (`store/StoreClient.java:88`) and Keycloak with OIDC; no other component's database or classes touched |
| MACH-03 | MUST | met | Every implemented operation is in `docs/openapi-decided.yaml`; the file is served at `/v1/openapi.yaml` (`api/OpenApiController.java`) and fed to the fuzzer. Note: the `/openapi.yaml` endpoints themselves are extra routing not in the contract |
| MACH-06 | SHOULD | met | No sessions or locks; the only in-process state is a per-instance upload semaphore (`api/ApiFilter.java:64`), designed as admission control (D102) |
| MACH-07 | MUST | met | All settings come from env (`application.yaml:46-67`, `compose.yaml`); store secrets generated into 600-mode `.env` at start (`stack.sh`). The Keycloak test password in `keycloak/realm-simpl.json` is a spec-required test credential |
| MACH-09 | SHOULD | met | Pinned containers; no fixed instance count; `server.shutdown: graceful` + `stop_grace_period` (`compose.yaml:6,66`, `application.yaml:3`) |

### MSV (5 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| MSV-02 | MUST | met | One Fuseki dataset used only by the backend; Keycloak uses its own h2 volume (`compose.yaml:49`); store has no edge-network route |
| MSV-04 | MUST | not applicable | D45: no events published or consumed; pull only. No consumer code exists to be idempotent |
| MSV-06 | MUST | met | Store: 2 s connect, 2x read retry 200/400 ms, no update retry, 503 with Retry-After ("`StoreClient.java`", `ProblemFactory.storeUnavailable`); Keycloak: 2 s key fetch, cached keys keep working, fail closed 503 (`RealmKeyManager.java`) |
| MSV-09 | MUST | met | `ObservabilityFilter.java`: reads/creates `X-Correlation-Id`, echoes it; `OutgoingHeaders.java` forwards traceparent and correlation id to store and Keycloak; MDC carries it into every log line |
| MSV-10 | SHOULD | met | Logstash JSON console logs (`application.yaml:40-42`); Prometheus metrics per operation registered at 0 (`observability/OperationMetrics.java`) |

### OWT and OWA (7 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OWT-A02 | MUST | met | No actuator through the proxy (`nginx/nginx.conf.template` `/actuator` 404); management port unpublished; fixed problem bodies, no stack traces (`api/ProblemAdvice.java:67-70`); CSP, nosniff, frame-deny headers on the UI |
| OWT-A04 | MUST | partly | Standard crypto only (`TokenVerifier` RS256 via Nimbus, `HashUtil` JCA SHA-256); no secrets in code or logs. Local stack is plain HTTP on 127.0.0.1 and at-rest encryption is delegated to the platform (D185, recorded) |
| OWT-A07 | MUST | partly | Signature, issuer, audience, expiry checked on every call (`TokenVerifier.java:38-100`); no credentials in URLs. Missing leg: no limit on repeated failed tokens in this build (delegated to gateway, D164) |
| OWT-A08 | MUST | met | Uploads validated before use (Jena parse plus S1-S7); SPARQL built with `ParameterizedSparqlString` parameters (`store/VocabularyStore.java`); no unsafe deserialisation; images pinned by digest |
| OWT-A09 | MUST | met (component scope) | 401, 403, store failures, admin changes logged without sensitive data (`ApiFilter` request log, `ProblemAdvice`), error counters per operation and status give an alert point; alert routing itself is the platform (D185) |
| OWT-A10 | MUST | met | Unknown key id fails closed with 503 (`RealmKeyManager.findKey`); every error has a defined problem body (`ProblemFactory`); a failed write stores nothing (one conditional update, `VocabularyService`) |
| OWA-API8 | SHOULD | met | Contract server URL is https (`docs/openapi-decided.yaml:21-23`); no CORS because UI and API share one origin; security headers in nginx; no verbose errors |

### REUSE (9 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| REUSE-01 | MUST | met | JWT via Nimbus 10.11, login via Keycloak, crypto via JCA, secrets via env; no own parsing or hashing schemes. UI auth via `oidc-client-ts` |
| REUSE-02 | SHOULD | met | Turtle via Jena RIOT (`validation/TurtleValidator.java:96`), n3 in the browser (`ui/src/turtle.ts`), JSON via Jackson, multipart via the servlet API, YAML via SnakeYAML; no format hand-parsed |
| REUSE-03 | SHOULD | met | Store is Fuseki, identity is Keycloak, proxy is nginx, all configured, none implemented in the component |
| REUSE-04 | MUST | met | HTTP with OpenAPI, OIDC, RFC 9457 problem details with Belgif/Simpl URNs, JSON; no own envelope or protocol |
| REUSE-05 | SHOULD | met | Catalogue checked item by item: Keycloak, Fuseki reused; every unused catalogue entry (Spring Cloud Gateway, OpenBao, Kafka, MinIO, EDC, simpl-http-client, participant-fe-components, Neo4j, EJBCA, PostgreSQL, UVdesk) has a recorded reason in REUSE.md |
| REUSE-06 | SHOULD | met | Patterns named and located in REUSE.md (circuit breaker, optimistic concurrency with conditional write, single-flight cache, admission control); each solves a real problem present in this build. I found no pattern applied without its problem |
| REUSE-07 | MUST | met | REUSE.md covers each capability with product, version, location or build reason |
| REUSE-09 | SHOULD | met | No vendored or patched library code; the only image edit is deleting the unused Silk jar from the Fuseki image (`Dockerfile.store`) |
| REUSE-08 was not in the review set (check tool); SECURITY-SCAN.md shows 0 CRITICAL with reasons for remaining HIGH | | | |

### NFR (6 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| NFR-05 | SHOULD | met (with doc error) | Every store query verified to carry LIMIT; page size 100; search arrays 100; one reference query per upload with LIMIT 1001; key cache holds one JWK set; 4 upload slots; CPU and memory limits on every service (`compose.yaml:29-32,99-103,125-129`). Fault: QUALITY.md says the store has 2 GB while the default is 4g |
| NFR-06 | MUST | met | RTO 30 min, RPO 24 h stated (QUALITY.md Q3); `ops/backup.sh`, `ops/restore.sh` (load to new dataset, count check, replace only on match), `ops/test-backup-restore.sh`, schedules in `ops/schedules/`. Availability itself declared not measurable (D191) |
| NFR-08 | SHOULD | met | Structured JSON logs with correlation id, trace id, operation id, user id; Prometheus counters, timers and per-error-status counters; traceparent forwarded to all outgoing calls (`observability/OutgoingHeaders.java`) |
| NFR-11 | SHOULD | partly | All backend and store config is env or mounted files, but the UI image bakes `runtime/app-config.json` and `runtime/nginx.conf` at build time (`Dockerfile.ui`), including the Keycloak URL. They are regenerated per run by `stack.sh`, so the values are not host-specific, yet the mechanism is config in the image |
| NFR-12 | SHOULD | met | Design load named in the decisions (D99: 20 reads/s plus 1 write/s, 1000 vocabularies, 20 versions each) and restated in QUALITY.md and architecture.md; scaling paths documented |
| NFR-13 | MUST | met | QUALITY.md gives target, measured value and verdict for Q1 to Q6 and states availability as not measured with the reason (D191) |

### PRIN (5 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| PRIN-01 | MUST | met | No speculative layers; every component maps to a decision (filter order D51/D67, breaker D103, key cache D44, slots D92). Warts: `QueryParams.requireSingle` (`QueryParams.java:91`) is dead code and `Pagination.parse` (`Pagination.java:23`) is used only by tests while the service has `VocabularyService.parsePaginationInto` |
| PRIN-02 | MUST | met | TRACEABILITY.md maps every story AC to an implementation; extra endpoints (health, openapi.yaml, healthz) each trace to a decision or operational need |
| PRIN-03 | SHOULD | met | Interfaces were deliberately avoided (D135); abstractions that exist have a use (two store clients share the breaker bean) |
| PRIN-05 | MUST | met | Every limit, timeout and URL lives in `AppProperties` with env override and documented default (`application.yaml:46-67`, `compose.yaml` variables with D202 defaults) |
| PRIN-06 | MUST | met | All settings have defaults; the store passwords are empty by default, but D131 explicitly requires `stack.sh` to create secrets first, so the exception of the rule applies |

### SOA-05 (1 rule)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| SOA-05 | SHOULD | met | The decided contract declares 503 responses on the operations that need the store or Keycloak (D44); health is public; no unrelated dependency makes a read fail |

### API (23 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| API-01 | MUST | met | CDM delivered with the API: `input/cdm/vocabulary-manager-be.md`, mapped to the API in `docs/glossary.md` and `docs/logical-data-model.md` |
| API-02 | SHOULD | partly | Wire schemas use the published contract names (`VocabularyCategory` vs CDM `InternalVocabulary`); the mapping is traced, but schemas do not reference the CDM and the differences stay open owner points (glossary header) |
| API-03 | SHOULD | met | The published contract is hand-written input; `openapi-decided.yaml` is derived from it by `ops/generate-openapi-decided.py` applying decisions, never from code |
| API-10 | SHOULD | met | `/vocabularies`, `/external-vocabularies`, `/content` |
| API-11 | SHOULD | met | GET reads, POST creates and triggers searches, PATCH status updates, DELETE removes the external registration |
| API-15 | SHOULD | met | No British spellings in property names (only the standard `authorizationCode` of the OAuth flow) |
| API-19 | SHOULD | met | Business names (`createdBy`, `latestVersionHref`, `contentHref`), no type-formatted names |
| API-22 | SHOULD | met | Realistic examples (`docs/openapi-decided.yaml:157`, `/vocabularies/HealthcareVocabulary/versions/1`) |
| API-28 | SHOULD | met | Collections, documents and controller resources (`/vocabularies/searches`, `/external-vocabularies/content`) |
| API-30 | SHOULD | met | `/vocabularies/{vocabularyName}` and detail subpaths as required |
| API-35 | SHOULD | met | Store queries set Accept (`StoreClient.doQuery`); key fetch sets Accept (`RealmKeyManager.doFetch`); updates set their content type |
| API-49 | SHOULD | met | `info.description` states the business purpose for the Governance Authority |
| API-50 | SHOULD | partly | The identity is the `name` property (and `version`); there is no generic `id` or `code` property and the rule as written looks for one. Consistent everywhere, so the gap is formal |
| API-51 | SHOULD | met | References are named after the relation (`latestVersionHref`, `contentHref`, `namespaceUri`) |
| API-54 | SHOULD | not applicable | No identifier-typed schemas exist (identity is the name path parameter) |
| API-55 | SHOULD | not applicable | No standardised business identifier applies |
| API-58 | SHOULD | met | Closed value sets carry `enum` in the contract (`docs/openapi-decided.yaml:1053,1069,1337`) |
| API-60 | SHOULD | met | Required parameters carry `required: true` (`docs/openapi-decided.yaml:982,992`) |
| API-62 | MUST | not applicable | No Kafka events (D45); the rule fires only for services that publish or consume Kafka |
| API-79 | SHOULD | not applicable | No topics exist |
| API-80 | SHOULD | not applicable | No topics exist |

### CODE (24 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| CODE-06 | MUST | met | Methods are cohesive; validators, mappers and services each do one bounded job |
| CODE-09 | MUST | met | No flag-switched merged methods found |
| CODE-11 | MUST | not met | Concrete collaborators everywhere; recorded as deviation D135 with 94.04 percent coverage as mitigation |
| CODE-14 | MUST | met | All identifiers English |
| CODE-15 | MUST | met | All comments English |
| CODE-16 | MUST | met | Code reads well; the big classes are table-like, not tangled |
| CODE-17 | MUST | met | Descriptive names throughout |
| CODE-20 | MUST | met | Error paths log store failure texts, and the request log carries operation, status, vocabulary name and version through MDC (`ApiFilter.java:130-150`) |
| CODE-21 | SHOULD | not met | Spring Boot logback structured logging, not the Simpl Log4J wrapper (recorded D105; wrapper not in the build input) |
| CODE-24 | MUST | met | Info for normal requests, warn for client faults, error for store 500-class faults (`ProblemAdvice.java:44-70`) |
| CODE-25 | SHOULD | met | `log.error` only for store and unexpected failures |
| CODE-30 | SHOULD | met | MDC fields on every line (`ObservabilityFilter.java`) |
| CODE-32 | SHOULD | met | User id is the token subject; email and creator are never logged |
| CODE-33 | SHOULD | partly | No shared Simpl base exception available: exceptions are own (`ProblemException`, `StoreException`, `AuthException`), one hierarchy but not the shared one. Not recorded as a deviation |
| CODE-34 | MUST | met | Global `@RestControllerAdvice` plus the filter and error controller map all exceptions (`ProblemAdvice`, `ApiErrorController`) |
| CODE-35 | MUST | met | Architecture exceptions (ProblemException), Java API exceptions (MultipartException, servlet), third party (store, Keycloak) each have handlers |
| CODE-36 | MUST | met | Every problem type maps to a status, title, detail and issue shape (`ProblemFactory`, D48, D55) |
| CODE-44 | SHOULD | not met | Problem types are string constants, no per-category error code enum. Not recorded |
| CODE-45 | SHOULD | partly | In local build the backend enforces auth itself behind nginx (D17); no gateway route exists here. Platform production arrangement is recorded in decisions but not as a CODE-45 deviation |
| CODE-46 | SHOULD | met | Resilience4j breakers wrap store and key fetch (`config/ResilienceConfig.java`, both call sites) |
| CODE-48 | SHOULD | met | Constructor injection through Spring beans everywhere |
| CODE-50 | SHOULD | partly | Logs go to stdout in JSON, ready for a collector; no collector runs in this build (D105) |
| CODE-52 | SHOULD | not met | Not the common Simpl-Open log format (recorded D105) |
| CODE-54 | MUST | met | Formatting (Spotless, Prettier), naming and error handling follow the decided guidelines |
| CODE-55 | SHOULD | met | Java: Spotless configured; TS and Vue: ESLint and Prettier configured (`backend/pom.xml`, `ui/package.json`, `ui/eslint.config.js`) |

### ARCH (23 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| ARCH-01 | SHOULD | met | Content base URL and issuer are configuration; no hidden central dependency |
| ARCH-02 | MUST | met | Consumers use the published API and the pull-only search operations (D45) |
| ARCH-04 | SHOULD | met | Runtime dependencies: Keycloak and Fuseki only, both named and needed |
| ARCH-05 | SHOULD | met | API is business-oriented; no SPARQL, graph or framework details leak |
| ARCH-07 | MUST | partly | Backend scales to two on one store (D102 and compose), but the store itself is one Fuseki container with a single local volume, and Keycloak is one instance |
| ARCH-08 | SHOULD | met | `LICENSE` is EUPL 1.2; the specification is open |
| ARCH-09 | SHOULD | met | No cloud vendor SDKs; Fuseki, Keycloak, nginx are portable |
| ARCH-11 | SHOULD | met | Search and content operations are generic for any consumer |
| ARCH-13 | SHOULD | met | README and api-notes describe protocols and contracts, not participant internals |
| ARCH-14 | SHOULD | met | Resource values are overridable variables with defaults (D202 in `compose.yaml`) |
| ARCH-17 | MUST | partly | Token checks, role checks, store ACL, secret generation are in the build; TLS in transit and encryption at rest are delegated (D185, recorded) |
| ARCH-18 | MUST | met | Conditional writes with change token, SHA-256 content hash, restore count check, signature-checked tokens |
| ARCH-19 | MUST | partly | Recovery measured and tested; availability not measured (D191) and the store has no HA configuration in the build |
| ARCH-20 | MUST | met | `createdBy` is the only personal datum; not logged, marked in the model; token subject used for logs |
| ARCH-22 | SHOULD | not applicable | No service registry or catalogue is provided in this factory build |
| ARCH-23 | SHOULD | met | `info.description` plus README and docs describe business purpose and interface |
| ARCH-24 | SHOULD | met | Own image build per service via `stack.sh` |
| ARCH-25 | SHOULD | met | One capability: vocabulary management and caching |
| ARCH-26 | SHOULD | met | Only the backend touches the Fuseki dataset |
| ARCH-27 | SHOULD | partly | No events are published; D45 deliberately chooses pull semantics and states why |
| ARCH-28 | SHOULD | met | No long-running work is held unboundedly; 45 s store update budget and 30 s write budget end in 503 |
| ARCH-30 | SHOULD | met | Two least-privilege roles, separate Fuseki read/update/admin users, non-root containers |
| ARCH-31 | SHOULD | met | nginx limits and headers, full backend re-check in `ApiFilter`, store-side ACL in shiro.ini |
| ARCH-33 | SHOULD | met | Store reads retried twice with backoff (`StoreClient.query`); losing write conflicts retried with jittered backoff (`VocabularyService.sleepBackoff`) |
| ARCH-34 | SHOULD | met | Breakers on both outgoing call types |

### DATA (28 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| DATA-01 | SHOULD | met | `input/cdm/vocabulary-manager-be.md`, mermaid class diagram |
| DATA-02 | SHOULD | partly | `docs/logical-data-model.md` is the logical model, as narrative tables, not a UML diagram |
| DATA-03 | SHOULD | partly | Physical layout (four named graphs, chunking) is documented in tables, not a PDM diagram |
| DATA-04 | SHOULD | met | Entities and attributes are business terms |
| DATA-05 | SHOULD | met | No UUID, database key, audit or password attributes in the CDM |
| DATA-06 | SHOULD | met | Relationships are associations; no attribute duplicates one |
| DATA-07 | SHOULD | met | Status value sets listed (cdm vocabulary-manager-be.md:133-135) |
| DATA-08 | SHOULD | met | Verbs on associations (creates and manages, has versions, deprecates) |
| DATA-09 | SHOULD | met | UML classes with business nouns |
| DATA-10 | SHOULD | met | ISO-8601, Turtle content, namespace URIs; no int or varchar |
| DATA-11 | SHOULD | met | No boolean flags |
| DATA-12 | SHOULD | met | `creationDate` and `lastUpdateDate`, named after events in the vocabulary lifecycle |
| DATA-13 | SHOULD | met | Multiplicities at both ends of every association (cdm lines 116-128) |
| DATA-14 | SHOULD | met | Search request shapes are modelled, but as owned read concepts with own descriptions; no transport DTOs |
| DATA-15 | SHOULD | met | Clean separation |
| DATA-16 | SHOULD | met | No duplicates found |
| DATA-17 | SHOULD | not met | The LDM is not a UML class diagram |
| DATA-19 | SHOULD | partly | Types are given per attribute (xsd:integer, base64 chunk); candidate keys are implied (name, name plus version) but not declared per class |
| DATA-20 | SHOULD | not met | No UML multiplicities in the LDM |
| DATA-21 | SHOULD | not applicable | No many-to-many with data exists |
| DATA-22 | SHOULD | partly | RDF graph layout documented; no class-per-table model, which does not fit RDF |
| DATA-23 | SHOULD | met | The store layout table gives the RDF term and physical type per attribute (`docs/logical-data-model.md`) |
| DATA-24 | SHOULD | met | Keys and identity terms are stated (name unique, version key, content reference) |
| DATA-25 | SHOULD | partly | Index behaviour is discussed for queries (D188) but no access-structure list is documented |
| DATA-26 | MUST | met | Each decision-driven change is mirrored in `docs/logical-data-model.md` (D2, D207) |
| DATA-27 | MUST | met | Decided changes are applied to `openapi-decided.yaml` via the generator script |
| DATA-28 | MUST | met | Docs, glossary and api-notes updated with the same decisions |
| DATA-29 | MUST | met | CDM, decided contract, glossary and docs live in one build tree with one decision set |

### SEC (9 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| SEC-01 | MUST | met | `THREATS.md`: STRIDE table, mitigations and decisions, present before the build |
| SEC-02 | MUST | not applicable | Secure Development Guideline is not in the build input (the rule hint says it cannot be checked) |
| SEC-07 | SHOULD | met | Contract declares an oauth2 security scheme; the service validates Keycloak realm tokens (issuer `.../realms/simpl`) |
| SEC-11 | SHOULD | not met | No central ELK shipping in this build (recorded D105) |
| SEC-12 | SHOULD | partly | No Spring Cloud Gateway in the build; the backend enforces the same rules locally, platform gateway planned (D17). Recorded under D164/D185 but not for SEC-12 itself |
| SEC-13 | SHOULD | not applicable | No Tier 2 agent-to-agent operations exist |
| SEC-15 | SHOULD | not applicable | No agent-to-agent calls |
| SEC-22 | SHOULD | met | `stack.sh` generates technical admin accounts (Keycloak admin, Fuseki adminuser); no personal accounts |
| SEC-23 | SHOULD | met | Rights are realm roles (`GA_VOCABULARY_ADMIN`, `GA_VOCABULARY_VIEWER`); users hold roles (`keycloak/realm-simpl.json`) |

### OPS (5 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OPS-01 | SHOULD | met | No OVH or managed service references anywhere |
| OPS-02 | SHOULD | met | Fixtures and smoke data are synthesised with unique run ids (`smoke.sh`) |
| OPS-03 | SHOULD | not applicable | No production-derived dataset is used |
| OPS-17 | SHOULD | not applicable | No git repository, branches or CI exist in the factory |
| OPS-29 | SHOULD | not applicable | No Helm chart exists (recorded) |
| OPS-37 | MUST | not met | No pipeline file exists; Spotless, ESLint, Prettier and tests run as local scripts (recorded D95) |

### OWASP, UX, SEC-X01, SIMPL-S01 (6 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OWASP-01 | MUST | met | OWASP concerns are covered by the OWASP rules above and THREATS.md |
| OWASP-05 | MUST | met | THREATS.md is a per-category threat model with decisions |
| OWASP-10 | MUST | partly | Security events are logged and counted; "monitored" has no component-side implementation; alert routing is platform scope |
| UX-01 | MUST | not applicable | No UX guideline is in the build input; the profile substitutes PrimeVue and Tailwind (E6, D167); axe runs clean |
| SEC-X01 | MUST | partly | No credential is reused across channels; store and Keycloak outbounds are separately configured, JWKS needs none. Missing leg: a missing store credential does not refuse start-up; it fails per request |
| SIMPL-S01 | MUST | not applicable | No Tier 2 channel exists in this build |

## 3. Disagreements with the build's own documents

1. **DEVIATIONS.md coverage claim is overstated.** It says it lists every rule the build does not follow. Missing: CODE-33 (partly, no shared exception base), CODE-44 (not met, no error-code enum), CODE-45 (partly, no gateway route), ARCH-07 and ARCH-19 (partly, store and Keycloak run single), ARCH-22 (not applicable, no registry), NFR-11 (partly, UI configuration baked into the image), SEC-X01 (partly, no start-up refusal). Several SHOULD rules can be tolerated silently, but the file's own claim is "every".
2. **OWT-A09 graded too harshly by the build.** DEVIATIONS.md records OWT-A09 as not met because alerting is unimplemented. The component side (log without sensitive data, error metrics per operation and status) is met; the alert routing is platform scope by the same D185 the file cites. Met, with the platform note.
3. **OWT-A04 graded too harshly.** The build records it as a deviation, but standard libraries, no secrets in code or logs, and no home-made signing are all met; only the local transport leg is delegated. Partly, not a full miss.
4. **QUALITY.md store memory statement is wrong.** "store 2 CPU and 2 GB" against `STORE_MEMORY:-4g` in compose.yaml and the `.env` written by stack.sh. The rest of NFR-05 in QUALITY.md checks out against the code, including the "no query without a limit" claim, which I verified in VocabularyStore.
5. **REUSE.md is accurate.** I could not falsify a line in it; every claim (Nimbus, Jena, n3, Resilience4j, catalogue reasons) matches the code.
6. **No verdict reversal.** I found no rule the build reports as met that my reading shows as not met, besides the QUALITY.md figure above. The declared deviations (CODE-11, CODE-21, CODE-52, SEC-11, OWT-A03 without CI gate) all match what the code shows.

## 4. Findings for the next run

1. **Decisions should settle the authentication integration choice.** D135 accepted no-interface design against CODE-11. Either the decision should be raised to a confirmed deviation of CODE-11, or Spring Security's OAuth2 resource server should be named as the expected route; a hand-rolled `ApiFilter` plus `TokenVerifier` is the pattern most likely to drift from the guideline.
2. **SEC-X01 needs a start-up check.** A one-line fail-fast that refuses to start when a configured-outgoing credential (store read or update password) is blank would turn this rule from partly to met. Put it in the next brief.
3. **Make the deviation file verifiable.** Ask the code writer to list every rule graded below met, including partly, with the decision or library absence behind it. The current list misses eight.
4. **Ask for the decided-contract provenance to be stated in the brief.** The published OpenAPI is input; D79 and friends change behaviour beyond it and the served contract is generated. A rule that says which of the two files is authoritative for fuzzing and consumers would end the ambiguity that REUSE.md's D93 note papers over.
5. **NFR-11 and the UI image.** Mount `app-config.json` and `nginx.conf` at start (they already exist as runtime files) instead of copying them into the image, or record the bake-in as an accepted deviation.
6. **LDM and PDM documentation.** For an RDF store, the UML-only LDM and PDM rules fit poorly. Either accept graph-shaped documentation as the physical model in a decision (then DATA-17/20 are not applicable), or provide a UML export of the four graphs and terms.
7. **Fix the small over-engineering left.** Delete `QueryParams.requireSingle` and drop the production-duplicate `Pagination.parse` (keep it for tests only or use it in production, not both).
8. **QUALITY.md accuracy.** Correct the store memory line and add the container defaults as one table generated from compose.yaml, so figures cannot drift from the code.
