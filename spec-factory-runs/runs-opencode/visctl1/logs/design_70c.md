I have read the rules, decisions, catalogue, all backend sources, configs, docs and the three self assessment files. Here is the review.

# Design review

Review scope: all rules with `check: review` whose `steps` contain 70: 160 rules in 18 prefixes (58 MUST, 102 SHOULD), plus the build's own `DEVIATIONS.md`, `REUSE.md`, `QUALITY.md`, checked against the code.

## In short

**Overall verdicts per level:** MUST: 44 met, 7 partly, 4 not met, 3 not applicable. SHOULD: 66 met, 13 partly, 15 not met, 8 not applicable.

**Per prefix (judged rules, n/a excluded):**

| Prefix | MUST | SHOULD |
| --- | --- | --- |
| API | 1 met, 0 partly, 0 not met, 1 n/a | 12 met, 1 partly, 4 not met, 2 n/a |
| ARCH | 5 met, 0 partly, 1 not met | 16 met, 0 partly, 3 not met |
| CODE | 10 met, 2 partly, 1 not met | 5 met, 2 partly, 5 not met |
| DATA | 3 met, 1 partly | 16 met, 7 partly, 1 n/a |
| DDD | 2 met | - |
| MACH | 3 met | 2 met, 1 partly |
| MSV | 3 met, 1 n/a | 1 met |
| NFR | 2 met | 4 met |
| OPS | 0 met, 0 partly, 1 not met | 2 met, 3 n/a |
| OWA | - | 0 met, 1 partly |
| OWT | 3 met, 2 partly, 1 not met | - |
| OWASP | 2 met, 1 partly | - |
| PRIN | 3 met, 1 partly | 1 met |
| REUSE | 3 met | 4 met, 1 partly |
| SEC | 2 met, 1 partly | 2 met, 3 not met, 2 n/a |
| SEC-X01 | 1 met | - |
| SIMPL-S01 | 1 n/a | - |
| SOA | - | 1 met |
| UX | 1 met | - |

**Five most important findings:**

1. TLS in transit is absent everywhere (OWT-A04, ARCH-17 not met). The served contract advertises `https://vocabulary-manager.dev...` (`openapi-decided.yaml:19`) while every hop is plain HTTP. Recorded under D185, but the contract then does not match the delivered stack.
2. Graceful shutdown is claimed but not configured. `QUALITY.md:102` says "Spring Boot stops accepting requests"; there is no `server.shutdown: graceful` in `application.yaml`, so Tomcat kills in flight requests at SIGTERM (MACH-09, NFR-07 partly).
3. Security events are counted, not logged. 401 and 403 answers are never logged (`AuthFilter.java` has no log call), and the alert metrics that `THREATS.md:16,26,47` names (`vm.auth.failures`, `vm.authz.failures`, `vm.write.conflicts`, `vm.uploads.rejected`) do not exist in `OperationMetrics` (only `vocabulary.requests/errors/duration`).
4. Reuse gaps are not recorded: the catalogue offers OpenBao for secrets, `participant-common` libraries and Spring Cloud Gateway; none is used and no reason sits in `REUSE.md`. The UI also hand rolls the OIDC authorization code flow with PKCE and JWT claim decoding (`ui/src/auth.ts:70-115`) instead of an established OIDC library. Store passwords have defaults in code (`AppProperties.java:19-22`, `application.yaml:46-47`).
5. D87 promised a physical model "as SHACL shapes ... which the build's own tests run against stored data" and a diagram for the LDM. No shape file, no diagram exists. `DEVIATIONS.md` does not record this.

## Verdicts

### DDD (2 MUST)

| Rule | Level | Verdict | Evidence |
| --- | --- | --- | --- |
| DDD-03 | MUST | met | `docs/glossary.md` lists every term with a one line definition and CDM class, plus state tables; input glossary is richer but the component glossary is complete. |
| DDD-14 | MUST | met | The API uses only its own vocabulary (`api-notes.md`); Schema Manager appears only as a consumer; the CDM pairwise tables serve as the context map (D1). No EDC or other context terms in the API. |

### MACH (3 MUST, 3 SHOULD)

| Rule | Level | Verdict | Evidence |
| --- | --- | --- | --- |
| MACH-01 | SHOULD | met | Compose builds and deploys backend, proxy, fuseki, keycloak separately; backend can scale (D82, D189). |
| MACH-02 | MUST | met | The backend talks only to Fuseki (`FusekiStoreGateway`) and Keycloak (JWKS); no other component's store or classes. |
| MACH-03 | MUST | met | Contract first: `openapi-decided.yaml` served at `/v1/openapi.yaml` (`OpenApiController.java:19`), one operation table kept in step with it (D206). |
| MACH-06 | SHOULD | met | No session state; the only server side state is the JWKS cache, which is a refreshable copy of external state (`TokenService.java:119-159`). |
| MACH-07 | MUST | met | `AppProperties` + `application.yaml:40-49` read every value from env; `stack.sh:9-32` generates real secrets into `.env`. Note: dev defaults for `STORE_*_PASSWORD` sit in code. |
| MACH-09 | SHOULD | partly | Containers with limits and fast start yes; graceful stop not configured (no `server.shutdown: graceful`). |

### MSV (4 MUST, 1 SHOULD)

| Rule | Level | Verdict | Evidence |
| --- | --- | --- | --- |
| MSV-02 | MUST | met | Own Fuseki dataset and graphs (`Sparql.java:6-11`); no shared schema with any other component. |
| MSV-04 | MUST | not applicable | No events exist; D45 decided pull only, so there is no consumer to make idempotent. |
| MSV-06 | MUST | met | Per dependency behaviour decided and implemented: store 2 s connect, 10 s read, 45 s update, 2 read retries (`FusekiStoreGateway.java:44-93`), IdP key fetch fail closed to 503 (`TokenService.java:119-158`). |
| MSV-09 | MUST | met | `CorrelationFilter.java:30-51` sets traceparent and X-Correlation-Id, `HttpJwksFetcher` and `FusekiStoreGateway` forward both; MDC fields on every log line. |
| MSV-10 | SHOULD | met | Logstash structured logging (`application.yaml:33-38`) and Prometheus metrics per operation registered at 0 (`OperationMetrics.java:33-46`). |

### OWT (6 MUST)

| Rule | Level | Verdict | Evidence |
| --- | --- | --- | --- |
| OWT-A02 | MUST | met | No debug or admin endpoint reachable: management port 9090 internal, `/actuator` on the API port hits default deny (D67); no CORS configured; Tomcat HTML errors replaced by problem+json (`ProblemErrorReportValve.java`); no stack traces in responses. |
| OWT-A04 | MUST | not met | Plain HTTP on every hop; store secrets travel as Basic auth over that; recorded as D185 in `DEVIATIONS.md:29` but the contract says https. |
| OWT-A07 | MUST | partly | Tokens fully validated per call, signature, issuer, audience, expiry (`TokenService.java:51-79`); no credentials in URLs; repeated failure limiting deferred to the platform (D185). |
| OWT-A08 | MUST | met | No unsafe deserialisation: JSON into `JsonNode`, Turtle via Jena into triples; uploaded artefact checked before use (syntax, then semantic); SHA-256 stored per version (`VocabularyService.java:260-266`). |
| OWT-A09 | MUST | partly | Failures are counted (`vocabulary.errors` for 401/403/413) but not logged; the alerting metrics of THREATS.md do not exist; audit logging deferred (D185). |
| OWT-A10 | MUST | met | Every path has a decided outcome (405/400/401/404/406/415/413/409/503, `AuthFilter.java:56-175`); default deny; unknown kid fails closed to 503; conditional writes plus staging graph cleanup leave nothing half written. |

### OWA (1 SHOULD)

| Rule | Level | Verdict | Evidence |
| --- | --- | --- | --- |
| OWA-API8 | SHOULD | partly | UI served with CSP, nosniff, referrer policy (`nginx.conf:66-68`); errors never verbose; but no written CORS or TLS decision, no `http` vs `https` statement for the served contract. |

### REUSE (3 MUST, 5 SHOULD)

| Rule | Level | Verdict | Evidence |
| --- | --- | --- | --- |
| REUSE-01 | MUST | met | Token validation with nimbus-jose-jwt (`pom.xml:45-48`, `TokenService.java`); Turtle via Jena RIOT (`TurtleSyntax.java:70`), N3 in the browser (`turtle.ts:3`); no own crypto. Note: the UI OIDC client is hand written instead of a library. |
| REUSE-02 | SHOULD | met | Standard formats via Jena and N3; `RequestSupport` hand parsing is the decided check order, not a format parser; regex only scans prefix declarations for report locations (D171, recorded). |
| REUSE-03 | SHOULD | met | Fuseki as store, Keycloak as IdP, nginx as proxy; no own storage engine, queue or scheduler. |
| REUSE-04 | MUST | met | HTTP with OpenAPI, OIDC with Keycloak, JSON, RFC 9457 problem details with Belgif and Simpl types (`Problems.java:11-14`); no events, so no own envelope. |
| REUSE-05 | SHOULD | partly | Keycloak, Fuseki, nginx, Jena, PrimeVue per catalogue. Not reused and not recorded in `REUSE.md`: OpenBao (secrets), `participant-common` libraries, Spring Cloud Gateway; only the simpl-http-client reason is recorded (`DEVIATIONS.md:39`). |
| REUSE-06 | SHOULD | met | Patterns named and used where the problem exists (`REUSE.md:35-48`): circuit breaker only on the store dependency, conditional writes for concurrency, retries with backoff. No pattern without a problem. |
| REUSE-07 | MUST | met | `REUSE.md` capability table present and true against the code; completeness note under REUSE-05. |
| REUSE-09 | SHOULD | met | No vendored or patched library code; the removed Fuseki jar is a documented security mitigation, not a fork (`fuseki/Dockerfile:3-5`, `SECURITY-SCAN.md:14`). |

### NFR (2 MUST, 4 SHOULD)

| Rule | Level | Verdict | Evidence |
| --- | --- | --- | --- |
| NFR-05 | SHOULD | met | All queries LIMIT/OFFSET or VALUES-bounded; page size cap 100 (`VocabularyController.java:142`); 4 upload slots (`AuthFilter.java:42`); every container has CPU and memory limits (`compose.yaml:29-33,55-59,93-97,145-149`). Note: `referenceData` LIMIT 100000 and `allExternal` LIMIT 10000 are loose; `contentByNamespace` scans all externals per lookup. |
| NFR-06 | MUST | met | Availability, RTO 30 min, RPO 24 h stated; backup and restore scripts with staging and count check, round trip tested (`backup.sh`, `restore.sh`, `QUALITY.md:36-49`). |
| NFR-08 | SHOULD | met | Structured logs with correlation id and traceparent; per operation request, error and duration metrics; `traceparent` forwarded to Fuseki and Keycloak (`FusekiStoreGateway.java:159-166`). |
| NFR-11 | SHOULD | met | Config only through env or mounted files; no host paths in code or images; content base and URLs overridable. |
| NFR-12 | SHOULD | met | Q4 states the design load (1000 vocabularies, 20 versions) and scaling (limits overridable, D82 allows two or more instances on one store). |
| NFR-13 | MUST | met | `QUALITY.md` gives target and measured value for every Q target, with misses and reasons; DEVIATIONS repeats them. |

### PRIN (4 MUST, 1 SHOULD)

| Rule | Level | Verdict | Evidence |
| --- | --- | --- | --- |
| PRIN-01 | MUST | partly | Layers and the operation table are all traceable to decisions (D51, D67, D122, D206), but routing and role data exist twice (Spring MVC plus `OperationTable`) and controllers re-check what `AuthFilter` bounds; the strict-check decisions force it, still worth one validation point. |
| PRIN-02 | MUST | met | `TRACEABILITY.md` maps every story, AC and decision to code and own tests; the public OpenAPI path, `NegotiationFilter` (API-39) and the valve (D158) all trace. |
| PRIN-03 | SHOULD | met | Abstractions exist where a seam is useful (`StoreGateway`, `JwksFetcher`); the D135 single-implementation note is recorded. No speculative interfaces. |
| PRIN-05 | MUST | met | Ports, URLs, store credentials, content base, container limits all configurable with documented defaults (`AppProperties`, `compose.yaml`, D202). The 5 MB and 6 MB caps are decided constants, not deployment values. |
| PRIN-06 | MUST | met | The build starts with no user config: `.env` auto-created, `shiro.ini` rendered, jar and UI built by `stack.sh`; per-vocabulary limits and defaults are in place. |

### SOA (1 SHOULD)

| Rule | Level | Verdict | Evidence |
| --- | --- | --- | --- |
| SOA-05 | SHOULD | met | The store is infrastructure, and the store down case is decided and in the contract: 503, Belgif type, Retry-After 5 (`FusekiStoreGateway` to 503 mapping, D44); `/health` and `/openapi.yaml` serve without the store. |

### API (2 MUST, 17 SHOULD, 2 n/a)

| Rule | Level | Verdict | Evidence |
| --- | --- | --- | --- |
| API-01 | MUST | met | CDM delivered with the specs (`cdm/`), glossary maps wire names to CDM classes (`docs/glossary.md`, `docs/ldm.md`). |
| API-02 | SHOULD | not met | OpenAPI schemas are locally defined, not references to the CDM; deliberate (D26 wire names stay), recorded as owner questions. |
| API-03 | SHOULD | met | `openapi-decided.yaml` is a static, hand-maintained file; no code generation from controllers. |
| API-10 | SHOULD | partly | `/vocabularies`, `/external-vocabularies` are plural; `/v1/external-vocabulary/searches` is singular, inherited from the published contract. |
| API-11 | SHOULD | met | GET reads, POST creates and searches, PATCH status, DELETE removes, throughout `OperationTable.java:91-112`. |
| API-15 | SHOULD | met | Property names are American English throughout. |
| API-19 | SHOULD | met | `latestVersionHref`, `contentHref`, `createdBy`, `changelog` carry business meaning. |
| API-22 | SHOULD | met | Examples in the contract use real vocabularies and statuses, no `foo` or `string` placeholders. |
| API-28 | SHOULD | met | Documents, collections and controller style search endpoints; no mixed shapes. |
| API-30 | SHOULD | met | Details at `/vocabularies/{vocabularyName}` and versions at the sub path; content under `/content/{name}`. |
| API-35 | SHOULD | not met | The UI client sends no Accept header (`ui/src/api.ts:12-16`); the backend accepts a missing header, so it passes unnoticed. |
| API-49 | SHOULD | met | `info.description` states the business purpose (`openapi-decided.yaml:12`). |
| API-50 | SHOULD | not met | Identifiers are `vocabularyName`, `name` and `version`, never `id` or `code`; deliberate, matches the contract. |
| API-51 | SHOULD | met | Relations named after the relation (`latestVersionIri`, `vocabulary`, `contentHref`). |
| API-54 | SHOULD | not met | No identifier schema types ending in `Id` or `Code`; identifiers are inline strings. |
| API-55 | SHOULD | met | `vocabularyName` is the standardised business identifier used everywhere. |
| API-58 | SHOULD | met | `VocabularyStatus` enum declared; fixed value sets use enum (`vocabFilter` also validates at runtime). |
| API-60 | SHOULD | met | Required parameters marked required. |
| API-62 | MUST | not applicable | No Kafka events; D45 pull only. |
| API-79, API-80 | SHOULD | not applicable | No Kafka topics. |

### CODE (13 MUST, 12 SHOULD)

| Rule | Level | Verdict | Evidence |
| --- | --- | --- | --- |
| CODE-06 | MUST | met | Methods are single purpose (`VocabularyService.createVocabulary`, `patchVersionStatus`, `StoreClient` query builders). |
| CODE-09 | MUST | met | Similar looking conditional writes are kept as separate methods with their own guards, not merged. |
| CODE-11 | MUST | not met | Controllers depend on the concrete `VocabularyService`; only the transport has an interface. Recorded deviation (D135, D187). |
| CODE-14, CODE-15 | MUST | met | All identifiers and comments in English. |
| CODE-16, CODE-17 | MUST | met | Readable, descriptive names throughout; decisions referenced per method. |
| CODE-20 | MUST | met | Store errors log the status and store user name without the password (`ProblemHandler.java:57`); correlation id, operation id, name and version in MDC (`AuthFilter.java:108-114`). |
| CODE-21 | SHOULD | not met | Spring Boot logstash format, not the project Log4j wrapper or common Simpl-Open format; not in `DEVIATIONS.md`. |
| CODE-24 | MUST | met | WARN for store unavailable, ERROR for store 5xx and unexpected, nothing misfiled. |
| CODE-25 | SHOULD | met | ERROR only for immediate investigation cases. |
| CODE-30 | SHOULD | met | MDC correlation id, operation id, vocabulary name, version on protected requests. |
| CODE-32 | SHOULD | met | Authorization header never logged; creator emails stored but not logged (D80, D173). |
| CODE-33 | SHOULD | not met | No shared exception framework available; own uniform `ProblemException` hierarchy instead. |
| CODE-34, CODE-35, CODE-36 | MUST | met | One handler, one filter writer and one valve across framework, servlet, Tomcat and store exceptions; each base problem type has decided user text (`Problems.java`). |
| CODE-44 | SHOULD | partly | Error identity lives in URN problem types plus issue fields, not in error code enums. |
| CODE-45 | SHOULD | not met | No gateway in the build; D17 defers authorisation at the gateway to production. |
| CODE-46 | SHOULD | met | Own circuit breaker around every store call, tested (`CircuitBreaker.java`, `FusekiStoreGateway.java:148-187`). |
| CODE-48 | SHOULD | met | Constructor injection everywhere; no hardcoded wiring. |
| CODE-50 | SHOULD | not met | Console logs only, no central aggregation in the build; not named in `DEVIATIONS.md`. |
| CODE-52 | SHOULD | partly | Structured JSON with MDC fields, but not the documented Simpl-Open log format. |
| CODE-54 | MUST | partly | Naming, structure and error handling follow a consistent style; no formatting or lint enforcement (D95 deviation recorded). |
| CODE-55 | SHOULD | not met | No documented lint rules; ESLint, Spotless, Prettier absent (D95, D187 recorded). |

### ARCH (6 MUST, 19 SHOULD)

| Rule | Level | Verdict | Evidence |
| --- | --- | --- | --- |
| ARCH-01 | SHOULD | met | Federation friendly: content base configurable, external vocabularies as cached copies, no central ownership assumed. |
| ARCH-02 | MUST | met | Schema Manager consumes through the search API; replacing or adding components needs no change to this one. |
| ARCH-04 | SHOULD | met | Dependencies: Fuseki and Keycloak only. |
| ARCH-05 | SHOULD | met | API is business oriented; SPARQL and graph details are hidden behind the store package. |
| ARCH-07 | MUST | met | Conditional writes guarded by expected version, status and requestId allow two or more instances on one store (D82, D189); no single point of failure in the design. |
| ARCH-08, ARCH-09 | SHOULD | met | EUPL licence, open standards, no proprietary technology. |
| ARCH-11 | SHOULD | met | Search and content operations designed for consumers; composable. |
| ARCH-13 | SHOULD | met | `README.md` and `api-notes.md` describe consumption through the public API without assuming the consumer's implementation. |
| ARCH-14 | SHOULD | met | CPU and memory limits configurable through env. |
| ARCH-17 | MUST | not met | No TLS, no encryption at rest; D185 defers to the platform, recorded. |
| ARCH-18 | MUST | met | Integrity: conditional writes, requestId markers, SHA-256 per version, restore count check. |
| ARCH-19 | MUST | met | Availability: 503 with Retry-After, liveness separate from store state, tested backup and restore. |
| ARCH-20 | MUST | met | PII limited to the creator claim; headers and tokens never logged; subject data confined to the store. |
| ARCH-22 | SHOULD | not met | No service registry or catalogue registration in the build. |
| ARCH-23 | SHOULD | met | README and api-notes give business purpose and interface. |
| ARCH-24, ARCH-25 | SHOULD | met | One build path per service; one business capability. |
| ARCH-26 | SHOULD | met | API only; no shared database with any component. |
| ARCH-27 | SHOULD | not met | No events at all; D45 decided pull only, so the rule is set aside by a decision rather than met. |
| ARCH-28 | SHOULD | not met | Writes are synchronous by contract (201 in one request, D6); bounded by 4 upload slots. |
| ARCH-30 | SHOULD | met | Role table per operation, separate store read and update users, Keycloak on 127.0.0.1. |
| ARCH-31 | SHOULD | met | Controls at proxy, service and store layers plus network separation. |
| ARCH-33, ARCH-34 | SHOULD | met | Read retries with backoff and a circuit breaker on the store calls. |

### DATA (4 MUST, 23 SHOULD, 1 n/a)

| Rule | Level | Verdict | Evidence |
| --- | --- | --- | --- |
| DATA-01, DATA-02 | SHOULD | met | CDM input delivered with the build; `docs/ldm.md` is the logical model. |
| DATA-03 | SHOULD | partly | Physical form is prose in `ldm.md` plus RDF triples; the SHACL shapes that D87 promises do not exist, and there is no UML PDM. |
| DATA-04, DATA-05, DATA-06, DATA-07, DATA-08 | SHOULD | met | CDM is business only, name as identity, associations with verbs and multiplicities, status value sets listed. |
| DATA-09, DATA-10, DATA-11, DATA-12 | SHOULD | met | Business nouns, business types, no boolean flags, event-named dates (`creationDate`). |
| DATA-13 | SHOULD | met | Multiplicities shown at both ends in the CDM diagram. |
| DATA-14 | SHOULD | met | No DTO classes; search concepts marked as queries (D10, glossary). |
| DATA-15 | SHOULD | partly | The two search concepts stay in the CDM as query shapes, marked but still technical. |
| DATA-16 | SHOULD | met | D28 removes the duplicated description; decisions track attribute ownership. |
| DATA-17 | SHOULD | partly | The LDM is tables; the promised diagram is missing. |
| DATA-19 | SHOULD | met | Logical storage form with types and candidate keys (name, name plus version). |
| DATA-20 | SHOULD | partly | Multiplicities from the CDM are restated in prose, not shown on associations in `ldm.md`. |
| DATA-21 | SHOULD | not applicable | No many to many association carrying data. |
| DATA-22, DATA-24 | SHOULD | partly | Physical model is descriptive (dataset, graphs, IRI scheme) rather than a table diagram with keys. |
| DATA-23 | SHOULD | met | Physical types stated: xsd:integer, xsd:dateTime. |
| DATA-25 | SHOULD | partly | Only TDB2 and denormalised latest-version fields stated; no access structures defined. |
| DATA-26 | MUST | partly | The CDM is a pinned snapshot (D2); differences went to owner questions, not into the CDM. |
| DATA-27, DATA-28, DATA-29 | MUST | met | Contract changes in `openapi-decided.yaml`; docs updated; CDM snapshot, glossary and contract map to one source. |

### SEC (3 MUST, 5 SHOULD, 2 n/a)

| Rule | Level | Verdict | Evidence |
| --- | --- | --- | --- |
| SEC-01 | MUST | met | `THREATS.md` STRIDE model was produced (D186) with mitigations that match the code. |
| SEC-02 | MUST | partly | Secure handling in the code is strong; the guideline's lint and format enforcement is not in the pipeline (D95). |
| SEC-07 | SHOULD | met | OIDC through Keycloak realm simpl, audience mapper for `vocabulary-manager-be` (`realm-simpl.json:92-96`). |
| SEC-11 | SHOULD | not met | Console only, no ELK feed in the build. |
| SEC-12, SEC-13 | SHOULD | not met | No Spring Cloud Gateway in the build; the service enforces the rules itself (D17), production gateway deferred. |
| SEC-15 | SHOULD | not applicable | No agent to agent calls. |
| SEC-22 | SHOULD | not applicable | No agent administration in this build. |
| SEC-23 | SHOULD | met | Realm roles GA_VOCABULARY_ADMIN/VIEWER assigned to users, rights to roles in the realm import. |
| SEC-X01 | MUST | met | Accepted bearer tokens are never forwarded; outgoing channels use their own store credentials set from env; a missing store credential would break the call (no fallback to the inbound token). |
| SIMPL-S01 | MUST | not applicable | No Tier 2 participant channel exists in this build. |

### OPS (1 MUST, 2 SHOULD, 3 n/a)

| Rule | Level | Verdict | Evidence |
| --- | --- | --- | --- |
| OPS-01 | SHOULD | met | Local Fuseki, no OVH managed service. |
| OPS-02 | SHOULD | met | Tests use unique synthetic run ids; store never reset. |
| OPS-03, OPS-17, OPS-29 | SHOULD | not applicable | No production data, no git branches, no Helm chart in this build. |
| OPS-37 | MUST | not met | `mvn verify` has JaCoCo only; no formatter, lint or guideline check in the pipeline (D95, D187 recorded). |

### OWASP (3 MUST)

| Rule | Level | Verdict | Evidence |
| --- | --- | --- | --- |
| OWASP-01 | MUST | met | The OWT verdicts above show deliberate coverage of the top ten. |
| OWASP-05 | MUST | met | `THREATS.md` before and during implementation, matched to code (`TRACING`/D186). |
| OWASP-10 | MUST | partly | Validation failures and access denials produce metrics only; no log lines; monitoring is the platform's (D185). |

### UX (1 MUST)

| Rule | Level | Verdict | Evidence |
| --- | --- | --- | --- |
| UX-01 | MUST | met | axe script present (`scripts/ui-e2e-axe.mjs`), decided UI texts live in `texts.ts` with unit tests, accessibility attributes implemented (`QUALITY.md:83-96`). |

## Disagreements with the build's own documents

Where I find the build reports more than the code shows:

1. **Graceful shutdown** (`QUALITY.md:102-103`, `docs/architecture.md:65`): claimed as implemented. There is no `server.shutdown: graceful`, no stop configuration; MACH-09 and the claimed behaviour are partly, not met.
2. **Alert metrics** (`THREATS.md:16,26,47`): names `vm.auth.failures`, `vm.authz.failures`, `vm.store.failures`, `vm.write.conflicts`, `vm.uploads.rejected`. None exists; `OperationMetrics` implements only `vocabulary.requests/errors/duration`.
3. **Security event logging** (D185 row in `DEVIATIONS.md`): the deviation records only centralised audit logging as deferred, but even the local logging of 401 and 403 events is missing.
4. **D87 deliverables**: `docs/api-notes.md` and TRACEABILITY claim the D87 package; SHACL shapes and the LDM diagram are missing and absent from `DEVIATIONS.md`.
5. **`REUSE.md` completeness**: it says token validation reused with "no own OAuth client or JWT parser"; the UI hand writes the OIDC flow and JWT claim decoding, and `REUSE.md` names no reason for skipping OpenBao and the participant libraries from the catalogue.

Where the build reports not met and I agree: D83 (both store users read and write, shiro limit), D84 (public `openapi.yaml`), Q5's 2 HIGH in the backend image, and the D135 interface note. Those rows are honest.

## Findings for the next run

1. **Decisions**: add a shutdown decision: `server.shutdown: graceful` plus a compose stop timeout, so MACH-09 and the QUALITY claim become true.
2. **Decisions**: name the minimum security events the component must log itself (401, 403, 413, 500 with correlation id), separate from the platform audit trail.
3. **Decisions**: either require the D87 SHACL shapes and diagram or drop them from D87; a promised but missing deliverable is worse than none.
4. **REUSE-05**: require `REUSE.md` to carry a row for every catalogue capability the component touches, with reuse or a reason not to; especially OpenBao, `participant-common`, Spring Cloud Gateway, and an OIDC client library for the UI.
5. **Configuration rule**: forbid secret defaults in code; `stack.sh` already generates secrets, so the code defaults for `STORE_*_PASSWORD` can be removed or fail fast when absent.
6. **Briefs**: make the contract's TLS statement and the delivered transport agree in a factory build, or mark the `servers` URL as a production placeholder in the served contract.
7. **Rules**: OWT-A04, ARCH-17, OPS-37, CODE-21 and CODE-52 stay open in every run of this shape; add a local profile variant to `rules.json` or a decision that fixes them for factory builds, instead of repeating the same deviation row.

=== SUMMARY ===

The build is strong: contract first API, default deny with a decided order of checks, conditional SPARQL writes with retries, bounded queries and containers, a tested backup and restore round trip, structured logs with correlation ids, per operation metrics, and honest traceability from stories to tests. Reuse follows the catalogue for the store, identity provider, RDF parsing and problem format, with one small own circuit breaker that is justified and tested. The verdict on 160 reviewed rules is 110 met, 20 partly, 19 not met, 11 not applicable. Four MUST rules are not met: TLS and encryption at rest, guideline enforcement in the pipeline, and interface dependencies. Three more are only partly met. The main gaps are a graceful shutdown that is claimed but not configured, security events that are counted but never logged with their alert metrics missing, reuse gaps that went unrecorded (OpenBao, participant libraries, an OIDC client library), secret defaults in code, and D87 promises (SHACL shapes, LDM diagram) that were not delivered and not flagged.