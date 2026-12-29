# Design review

Independent design review of the Vocabulary Manager build (run 14, steps 40 to 70). I reviewed the 160 rules with `check: review` that include step 70, grouped by prefix. I read the code, compose file, docs and scripts first, then the build's own DEVIATIONS.md, REUSE.md and QUALITY.md.

## In short

- 160 rules reviewed. MUST: 56 rules, 41 met, 10 partly, 1 not met (CODE-11, recorded as a decided deviation), 4 not applicable. SHOULD: 104 rules, 67 met, 10 partly, 12 not met, 15 not applicable.
- By prefix: DDD 2/2 met. MACH 5 met, 1 partly. MSV 4 met, 1 n/a. OWT 3 met, 3 partly. OWASP 2 met, 1 partly. REUSE 7 met, 1 partly. NFR 6/6 met. PRIN 5/5 met. SOA 1 partly. API 13 met, 2 partly, 4 n/a, 2 MUST covered. CODE 20 met, 2 partly, 3 not met (all recorded). ARCH 18 met, 4 partly, 3 n/a. DATA 16 met, 3 partly, 8 not met, 1 n/a. SEC 4 met, 1 partly, 2 not met, 3 n/a. OPS 2 met, 4 n/a. UX and SIMPL n/a.
- The build is very strong: contract-first API, default deny request pipeline, conditional store updates with receipts, parameterised SPARQL only, breakers with bounded retries, JSON logs with trace and correlation ids, real container limits and health checks, honest deviation file.

Five most important findings:

1. SEC-X01 is not mentioned in DEVIATIONS.md, but the store credentials fall back to hard coded constants in `backend/src/main/resources/application.yaml:33-36` (`read-secret`, `update-secret`). A missing outgoing credential does not stop the component at start up.
2. Access denied events (401, 403) and administrative changes produce no log line; only counters. OWT-A09 and OWASP-10 are therefore only partly met, and neither is in DEVIATIONS.md.
3. No TLS inside the stack and no encryption at rest; deferral to the platform is recorded (D185), so OWT-A04, ARCH-17 and ARCH-19 stay partly.
4. REUSE.md and QUALITY.md claim "compose stop_grace_period", but `compose.yaml` has no such key; graceful shutdown comes from the application only.
5. No logical or physical data model as diagrams; the store layout lives in prose (`docs/architecture.md`). DATA LDM and PDM rules fail.

## Verdicts

### DDD

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| DDD-03 | MUST | met | `work/docs/glossary.md`: term table with CDM class column and state tables; every CDM class and exposed schema is mapped |
| DDD-14 | MUST | met | No other context's terms in the API; API speaks vocabulary terms (`OperationTable.java:25-144`); no EDC terms anywhere |

### MACH

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| MACH-01 | SHOULD | met | Backend, UI, proxy are separate images; jar built on host by `stack.sh:41-44`; backend deploys alone with its deps |
| MACH-02 | MUST | met | Backend talks to Fuseki (SPARQL HTTP) and Keycloak (JWKS) only; consumers use the published contract (`INTERFACES.md`, served at `/v1/openapi.yaml`) |
| MACH-03 | MUST | met | All 20 operations in `openapi-decided.yaml`; `fuzz-known.yaml` for the fuzz step; no code-only operation |
| MACH-06 | SHOULD | met | No session state; all state in Fuseki (arch `docs/architecture.md`); only transient per instance semaphore `UploadSlots.java` (D92, D102), harmless to serving |
| MACH-07 | MUST | partly | Config from env (`AppProperties.java`, compose env). But secrets fall back to constants in `application.yaml:34-36` (`read-secret`, `update-secret`); compose without `.env` would use them |
| MACH-09 | SHOULD | met | Containers for every service; `server.shutdown: graceful` (`application.yaml:5`); compose health checks; scale to 2 verified (D102) |

### MSV

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| MSV-02 | MUST | met | Only the backend uses the `vocabulary` dataset; store has no host port (`compose.yaml` fuseki service); scripts touch the store as operations |
| MSV-04 | MUST | not applicable | No Kafka or events in the contract or code (grep over input and work); notification is the synchronous response (step 12) |
| MSV-06 | MUST | met | Timeouts, bounded retries, breaker per dependency (`FusekiClient.java:29-32`, `RealmKeyProvider.java:31-32`, `ResilienceConfig.java`); 503 with Retry After |
| MSV-09 | MUST | met | `TraceContextFilter.java`: reads or creates traceparent and X-Correlation-Id, MDC, header returned and forwarded to store and JWKS |
| MSV-10 | SHOULD | met | JSON logs (`logback-spring.xml`), Prometheus counter, timers, error counters registered at 0 (`OperationMetrics.java`) |

### OWT

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OWT-A02 | MUST | met | No debug endpoints; actuator on internal-only port 8081 (`compose.yaml` expose 8081 not published); errors are problem+json without internals (`Problems.java`, `WebConfig.ProblemErrorReportValve`); same-origin UI, no CORS needed |
| OWT-A04 | MUST | partly | Crypto via JCA and Nimbus; no secrets in logs; but plain HTTP inside the stack and no at-rest encryption; deferral recorded (D185 in DEVIATIONS.md) |
| OWT-A07 | MUST | partly | Tokens validated on every call (signature, issuer, audience, expiry) in `TokenService.java`; credentials in headers, never URLs; repeated token failures not limited locally (D164 recorded) |
| OWT-A08 | MUST | met | Turtle parsed as data with Jena RIOT, never deserialised into code objects; base64 text storage; images pinned by digest (`compose.yaml`) |
| OWT-A09 | MUST | partly | Login and access denied events are counted (`vm_api_errors_total`) but not logged with userId; no log line on 401 or 403 (`RequestPipelineFilter.java:165-180`); no violation recorded in DEVIATIONS.md |
| OWT-A10 | MUST | met | Default deny (`RequestPipelineFilter`), unknown path 401 without token, every rejection mapped, failed writes store nothing (receipt guarded conditional updates) |

### OWA

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OWA-API8 | SHOULD | partly | Server URL is https (`openapi-decided.yaml:55`), OAuth2 scheme declared; but no CORS or security header rules stated in the contract; headers live in nginx confs only |

### REUSE

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| REUSE-01 | MUST | met | Nimbus JOSE for token validation, Keycloak for identity, keycloak-js with PKCE on the UI; own parts are fetch timing and check order, reason recorded in REUSE.md |
| REUSE-02 | SHOULD | met | Jena RIOT for Turtle, Jackson for JSON, n3 in the browser; no hand parsers (`TurtleDocument.java` uses RIOT) |
| REUSE-03 | SHOULD | met | Fuseki, Keycloak, nginx are configured products; nothing self built (infrastructure wise) |
| REUSE-04 | MUST | met | HTTP with OpenAPI, OIDC bearer tokens, JSON, RFC 9457 problem+json with belgif and simpl URNs |
| REUSE-05 | SHOULD | partly | REUSE.md covers identity, rdf store, ui stack, gateway, secrets, messaging with reasons; but two catalogue lines (http-client, participant-shared-code) are not addressed at all |
| REUSE-06 | SHOULD | met | Named patterns table in REUSE.md: circuit breaker, conditional write, default deny, retry with bounded backoff, upload slots, chunked values; code matches |
| REUSE-07 | MUST | met | One row per capability with product, version and reason, plus patterns table |
| REUSE-09 | SHOULD | met | No vendored or patched library code; Tomcat override is a managed version property (`pom.xml:35-37`) |

### NFR

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| NFR-05 | SHOULD | met | Every query has LIMIT and page bound at 100 (`VocabularyRepository.java`); keys cache bounded; 4 upload slots; CPU and memory limits on every service (`compose.yaml` deploy.resources.limits) |
| NFR-06 | MUST | met | Backup and restore scripts with live test and refusal path (`scripts/backup.sh`, `restore.sh`); RTO 30 min, RPO 24 h stated in QUALITY.md Q3 |
| NFR-08 | SHOULD | met | JSON logs with traceId and correlationId in every line; per operation rate, error and duration metrics; traceparent forwarded (`FusekiClient.java:140-147`) |
| NFR-11 | SHOULD | met | Config only through env and mounted files; no host paths in code; images from pinned digests |
| NFR-12 | SHOULD | met | Design load stated and measured: 1000 vocabularies times 20 versions, 20 reads per s, 1 write per s (QUALITY.md Q1, Q4, D99) |
| NFR-13 | MUST | met | QUALITY.md Q1 to Q6 give target, measured value and verdict per target; open parts and unmeasured scripts recorded. Nit: measurement scripts were in /tmp, not in the repo |

### PRIN

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| PRIN-01 | MUST | met | One Spring Boot service, one filter pipeline, one repository; the hand rolled operation table and error valve are needed by decisions (D67, D139, D158), each cited in code comments |
| PRIN-02 | MUST | met | TRACEABILITY.md maps all stories, criteria and decisions; every endpoint traces to `INTERFACES.md`; `/v1/openapi.yaml` traces to D87, `/config.json` to E4 |
| PRIN-03 | SHOULD | met | No interface with a single implementation and no test double; deviation D135 records that choice deliberately |
| PRIN-05 | MUST | met | Ports, URLs, audiences via env with defaults; decided limits (5 MB, 1 MB, 100) are constants fixed by decisions, not wrongly made configurable |
| PRIN-06 | MUST | met | Every setting has a working default (`application.yaml`); `.env` is generated by `stack.sh` itself (D131) |

### SOA

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| SOA-05 | SHOULD | partly | Reads survive Keycloak being down once keys are cached; behaviour per dependency is described in docs and health (DEGRADED), but the contract itself does not state which operation needs which dependency |

### API

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| API-01 | MUST | met | CDM in `input/cdm/vocabulary-manager-be.md`; glossary maps API names to CDM classes; CDM has an endpoint alignment section |
| API-02 | SHOULD | met | Wire schemas are the published contract; every business schema mapped to a CDM class in `docs/glossary.md`; wrappers stay mechanics |
| API-03 | SHOULD | met | Not generated from the code; no springdoc. `openapi-decided.yaml` is derived by `scripts/build-decided-openapi.py` from the published contract plus D79, a transformation of the spec, not spec-from-code |
| API-10 | SHOULD | partly | `/vocabularies` plural; `/external-vocabulary/searches` is singular, but that path comes from the published tier 1 contract and is kept as decided |
| API-11 | SHOULD | met | GET reads, POST creates, PATCH updates status, DELETE removes (`OperationTable.java`); searches as POST controllers |
| API-15 | SHOULD | met | No British spellings in spec or code (grep clean) |
| API-19 | SHOULD | met | Names are business meaning (name, status, changelog, creationDate); no type names like stringValue |
| API-22 | SHOULD | met | Examples are realistic (HealthcareVocabulary, DublinCoreTerms, real Turtle); no 'string' or 'foo' placeholders |
| API-28 | SHOULD | met | Documents, collections and controllers (searches, content); each path classifies cleanly |
| API-30 | SHOULD | met | Details at `/vocabularies/{vocabularyName}` with versions as sub resources |
| API-35 | SHOULD | met | `ui/src/api/client.ts` always sets Accept; `FusekiClient` and key fetch set Accept; nit: health probe call omits it |
| API-49 | SHOULD | met | info.description states business purpose for the Governance Authority, plus decided changes |
| API-50 | SHOULD | partly | Identity of every resource is `name`, not `id` or `code`; decided by the published contract and documented in the glossary |
| API-51 | SHOULD | met | References named after relations (latestVersion, latestVersionHref, contentHref) |
| API-54 | SHOULD | not applicable | No dedicated identifier schema types exist; identifiers are plain name strings per the published contract |
| API-55 | SHOULD | not applicable | No standardised business identifier in this domain |
| API-58 | SHOULD | met | Status and sort parameters declare enums (`VocabularyStatusQuery`, `VocabularyListSortQuery`) |
| API-60 | SHOULD | met | Path parameters carry `required: true`; required body fields listed per schema |
| API-62 | MUST | not applicable | No Kafka publisher or consumer exists in the build; no AsyncAPI needed |
| API-79 | SHOULD | not applicable | No Kafka topics exist |
| API-80 | SHOULD | not applicable | No Kafka topics exist |

### CODE

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| CODE-06 | MUST | met | Methods single purpose; long classes split into clear sections; names describe one action |
| CODE-09 | MUST | met | Similar blocks not merged: separate repository methods per write guard, no flag switching between behaviours |
| CODE-11 | MUST | not met | No interfaces anywhere; collaborators are concrete classes (deviation D135 records the reason; verdict stays not met) |
| CODE-14 | MUST | met | All identifiers English |
| CODE-15 | MUST | met | All comments and doc comments English |
| CODE-16 | MUST | met | Readable: ordered pipeline with numbered steps and per rule comments (`RequestPipelineFilter.java`) |
| CODE-17 | MUST | met | Descriptive names everywhere; no single letter names outside tiny scopes |
| CODE-20 | MUST | met | Failure paths log what failed and where (`GlobalExceptionHandler.java:39-63`), with MDC ids; access log at the proxies |
| CODE-21 | SHOULD | not met | Logstash JSON encoder instead of the Simpl LogWrapper; deviation D105 records it, LogWrapper not in the input |
| CODE-24 | MUST | met | warn for recoverable dependency trouble, error for unhandled, info for key load; levels fit |
| CODE-25 | SHOULD | met | Three error sites total, all investigate worthy |
| CODE-30 | SHOULD | met | MDC fields traceId, correlationId, operationId, vocabularyName, version, userId (`logback-spring.xml`, filters) |
| CODE-32 | SHOULD | met | No email or token content logged (D80); userId is the token subject |
| CODE-33 | SHOULD | met | One ProblemException hierarchy for API problems; store exceptions separate by kind with a base (`StoreException`) |
| CODE-34 | MUST | met | One `@RestControllerAdvice` plus the Tomcat valve; no scattered try/catch response mapping |
| CODE-35 | MUST | met | Handler covers store (architecture), multipart (framework) and catch all Exception with the decided 500 body |
| CODE-36 | MUST | met | Every problem type in `Problems.java` with status, title, detail and headers |
| CODE-44 | SHOULD | partly | Exception type is a URN plus status, not an error code enum; categories exist as URN families |
| CODE-45 | SHOULD | partly | API reachable through the nginx proxy and the UI nginx, but they do not authenticate; the backend checks tokens itself (E6, D17; recorded in REUSE.md) |
| CODE-46 | SHOULD | met | Resilience4j breakers around store calls and key fetch (`ResilienceConfig.java`, `FusekiClient.java:82-121`) |
| CODE-48 | SHOULD | met | All wiring via constructors and Spring DI; no `new` of collaborators in components |
| CODE-50 | SHOULD | met | JSON logs to stdout; container collector picks them up |
| CODE-52 | SHOULD | not met | Not the Simpl-Open format; deviation D105 records it |
| CODE-54 | MUST | met | Formatting and lint gates (Spotless, ESLint, Prettier) fail the build; naming and error rules followed |
| CODE-55 | SHOULD | met | Java: Spotless palantir format in `pom.xml`; TypeScript: ESLint plus Prettier configs in `ui/` |

### ARCH

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| ARCH-01 | SHOULD | met | Standalone build per D185; only Tier 1 provider dependency, run locally as the catalogue allows |
| ARCH-02 | MUST | met | Depends only on the published contract; no shared classes with other components |
| ARCH-04 | SHOULD | met | Runtime deps: Fuseki and Keycloak only, both required by the specs |
| ARCH-05 | SHOULD | met | API is business terms; the store's IRIs, receipts and chunks never surface in the contract |
| ARCH-07 | MUST | partly | Backend scales to 2 via `BACKEND_REPLICAS` (D102 verified); but Fuseki is a single node with no HA in the stack, and there is no Helm chart |
| ARCH-08 | SHOULD | met | EUPL 1.2 `LICENSE`; the contract is the public programme spec |
| ARCH-09 | SHOULD | met | No cloud vendor SDKs; only open products |
| ARCH-11 | SHOULD | met | Search and content operations are generic, contract published for reuse |
| ARCH-13 | SHOULD | met | README and api-notes describe protocol and contract, no participant internals |
| ARCH-14 | SHOULD | met | Configurable CPU and memory limits per service in compose |
| ARCH-17 | MUST | partly | Access control, secrets handling and internal network isolation are strong; but no TLS on any hop in the delivered stack (D185 deferral) |
| ARCH-18 | MUST | met | Conditional writes with receipts, one transaction per write, SHA-256 hashes, byte identical downloads, parameterised queries |
| ARCH-19 | MUST | partly | Backup, restore with refusal path, compaction; but single store instance, backups daily and manual |
| ARCH-20 | MUST | met | Only email claim as creator; no token or email in logs (D80); no other personal data in the model |
| ARCH-22 | SHOULD | not applicable | No service registry or catalogue exists in this factory environment; description documents exist |
| ARCH-23 | SHOULD | met | README plus info.description cover purpose and interface |
| ARCH-24 | SHOULD | met | Backend, UI, proxy each with own Dockerfile; backend deploys alone (store down profile proves it) |
| ARCH-25 | SHOULD | met | One capability: the BP02B vocabulary management scope |
| ARCH-26 | SHOULD | met | One dataset, one service; store on the internal network (D83) |
| ARCH-27 | SHOULD | not applicable | Contract is pull based (D45, searches); no event story anywhere; the reason is recorded in REUSE.md |
| ARCH-28 | SHOULD | not applicable | No interaction exists that needs no immediate answer; validation is synchronous by decision (D9) |
| ARCH-30 | SHOULD | partly | Least privilege on store users (read vs update), Keycloak roles; but backend container runs as root (no USER in `backend/Dockerfile`) |
| ARCH-31 | SHOULD | met | Proxy limits, firewall checks, token checks, role checks, input validation, parameterised store access, store on internal network |
| ARCH-33 | SHOULD | met | Bounded retries with backoff on reads and write re checks (`BACKOFF_MS`, `RETRY_BACKOFF_MS`) |
| ARCH-34 | SHOULD | met | Breakers on store and keys with metric state |

### DATA

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| DATA-01 | SHOULD | met | `input/cdm/vocabulary-manager-be.md`, UML class diagram in mermaid |
| DATA-02 | SHOULD | partly | The logical layout is a table in `docs/architecture.md`, traced to the CDM, but not a UML LDM |
| DATA-03 | SHOULD | not met | No PDM delivered; the physical layout lives only in code and prose |
| DATA-04 | SHOULD | met | CDM entities are business concepts; the store layering is documented separately |
| DATA-05 | SHOULD | met | No uuid, audit or security attributes; `latestVersion` and `authorityIdentifier` carry business meaning |
| DATA-06 | SHOULD | met | Relationships as associations (GovernanceAuthority creates, Vocabulary has versions) |
| DATA-07 | SHOULD | met | State and value sets listed (ACTIVE, DEPRECATED; warning codes) |
| DATA-08 | SHOULD | met | Associations carry verbs (creates and manages, has versions, registers) |
| DATA-09 | SHOULD | met | UML class diagram with noun class names |
| DATA-10 | SHOULD | met | Attributes untyped or business types; no int or varchar |
| DATA-11 | SHOULD | met | No boolean flags; deprecation is status |
| DATA-12 | SHOULD | met | creationDate and lastUpdateDate, decided business names |
| DATA-13 | SHOULD | met | Multiplicity at both ends of every association |
| DATA-14 | SHOULD | partly | VocabularySearch and ExternalVocabularySearch are API mechanics inside the CDM; glossary marks them as queries |
| DATA-15 | SHOULD | met | No technical classes mixed in; receipts and chunks documented as build machinery outside the CDM |
| DATA-16 | SHOULD | met | No duplicated attribute or relationship |
| DATA-17 | SHOULD | not met | LDM is a markdown table, not a UML class diagram |
| DATA-19 | SHOULD | partly | Keys and storage types described per class in the table, but no declared candidate keys in a model |
| DATA-20 | SHOULD | not met | No UML LDM, so no multiplicities in a model |
| DATA-21 | SHOULD | not applicable | No many to many with data; versions are one to many, aliases modelled as nodes |
| DATA-22 | SHOULD | not met | No PDM; for a triple store a table based PDM fits poorly, but none was adapted or justified |
| DATA-23 | SHOULD | not met | No PDM columns |
| DATA-24 | SHOULD | not met | No PDM keys; IRIs act as keys, undocumented as a model |
| DATA-25 | SHOULD | not met | No PDM access structures; store indexes undocumented |
| DATA-26 | MUST | partly | Decided deltas (description on version, createdBy, warning code set) are documented in the glossary and architecture, but the CDM file itself was not updated |
| DATA-27 | MUST | met | All decided changes are in the delivered contract (`openapi-decided.yaml`, D79, D110) |
| DATA-28 | MUST | met | Glossary, api-notes and architecture updated with the decided changes |
| DATA-29 | MUST | met | CDM and API in the same pipeline version; glossary maps each side to the other |

### SEC

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| SEC-01 | MUST | met | `THREATS.md`: STRIDE per operation group with mitigations, before implementation |
| SEC-02 | MUST | not applicable | Secure Development Guideline not available to the build |
| SEC-07 | SHOULD | met | OAuth2 scheme, Keycloak realm tokens validated with issuer and audience E7 checks |
| SEC-11 | SHOULD | not met | stdout JSON only; no ELK shipping in this stack (deviation D105 recorded) |
| SEC-12 | SHOULD | not met | No Spring Cloud Gateway tier 1 authorisation; nginx proxy forwards, the service decides (E6; reason recorded in REUSE.md) |
| SEC-13 | SHOULD | not applicable | No tier 2 agent to agent operations exist |
| SEC-15 | SHOULD | not applicable | No tier 2 HTTP calls exist |
| SEC-22 | SHOULD | met | Technical bootstrap admin with generated password; no personal accounts anywhere |
| SEC-23 | SHOULD | met | Realm roles (GA_VOCABULARY_ADMIN, GA_VOCABULARY_VIEWER) assigned to users, rights never direct to people |
| SEC-X01 | MUST | partly | Store read and update credentials are separate and named separately, but missing ones fall back to constants (`application.yaml:34-36`); the component does not refuse to start |

### OPS

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OPS-01 | SHOULD | met | Only self hosted products in compose; no OVH managed services |
| OPS-02 | SHOULD | met | Test fixtures synthetic (TestSupport, ui tests) |
| OPS-03 | SHOULD | not applicable | No production derived dataset exists |
| OPS-17 | SHOULD | not applicable | No git repository or branch settings exist in this artefact |
| OPS-29 | SHOULD | not applicable | No agent level chart; compose env variables play that role |
| OPS-37 | MUST | not applicable | No pipeline artefact here; gates instead run in `mvn verify` and the ui build from the start |

### OWASP

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OWASP-01 | MUST | met | Injection, broken auth, access control, integrity, size and SSRF all addressed; verified against each top ten item in code |
| OWASP-05 | MUST | met | `THREATS.md` before implementation, with decisions |
| OWASP-10 | MUST | partly | Security failures counted in metrics, but 401, 403 and administrative changes emit no log line with userId |

### UX and SIMPL

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| UX-01 | MUST | not applicable | UX guidelines not available; axe run and 0 violations reported in QUALITY.md Q6 |
| SIMPL-S01 | MUST | not applicable | No tier 2 channel exists in this build |

## Disagreements with the build's own documents

- The build does not report a deviation, and by implication reports it met: **SEC-X01**. I find it partly not met: `application.yaml:34-36` contains fallback credential constants, so a missing outgoing store credential does not stop the component at start up.
- The build implies **OWT-A09** and **OWASP-10** are met (THREATS.md claims every log line carries userId and an alert path exists). In the code, 401, 403, create and delete events produce no log line. This gap is missing from DEVIATIONS.md.
- Two **untrue claims**: REUSE.md (Graceful shutdown row) and QUALITY.md (NFR-07/NFR-08) both say "compose stop_grace_period", but `compose.yaml` contains no such key. The graceful shutdown itself is real (`application.yaml`), the compose claim is not.
- REUSE.md does not mention the catalogue lines **http-client** and **participant-shared-code** at all, so REUSE-05 is only partly met while REUSE.md reads as complete.
- I agree with the build on the other recorded deviations (D105, D135, D164, D166, D185, D193, Q5 images); I verified each reason in the code.
- Small nit: README says 370 tests, QUALITY.md says 378; the numbers come from different runs and should be aligned.

## Findings for the next run

1. Remove the credential fallbacks in `application.yaml`; make missing `STORE_READ_PASSWORD` or `STORE_UPDATE_PASSWORD` abort the start. This closes SEC-X01 and hardens MACH-07 and OWT-A04 at once.
2. Write an audit log line with userId and status on access denied, failed token validation, and on every write operation. Then OWT-A09, OWASP-10 and THREATS.md become true without a deviation note.
3. Record explicitly, in the brief or DEVIATIONS.md, that SEC-X01 requires fail fast start up on missing outgoing credentials; the build treats absent rules as met, which hides exactly this case.
4. Deliver the logical and physical data models as UML (or justify the triple store PDM and document the IRI as key and store indexes). Also add the two missing catalogue lines to REUSE.md.
5. Keep quality measurement scripts in the repo instead of /tmp so the measurements behind QUALITY.md are repeatable, and add `stop_grace_period` to compose or remove it from the docs.
6. For the platform deferred items (TLS in transit, at rest encryption, alerting), keep the D185 record but give the next run a checklist so that reviewers see at a glance which MUST rules are deferred and why.
