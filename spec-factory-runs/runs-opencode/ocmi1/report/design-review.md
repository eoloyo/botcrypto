# Design review

## 1. In short

**Rules reviewed:** 160 rules with `check: review` in step 70, across 18 prefixes.

| Level | Total | met | partly | not met | not applicable |
|---|---:|---:|---:|---:|---:|
| MUST | 58 | 31 | 13 | 9 | 5 |
| SHOULD | 102 | 66 | 18 | 2 | 16 |
| **All** | **160** | **97** | **31** | **11** | **21** |

| Prefix | N | met | partly | not met | n/a |
|---|---:|---:|---:|---:|---:|
| DDD | 2 | 1 | 1 | 0 | 0 |
| MACH | 6 | 5 | 1 | 0 | 0 |
| MSV | 5 | 4 | 0 | 0 | 1 |
| OWT | 6 | 3 | 1 | 2 | 0 |
| OWA | 1 | 0 | 1 | 0 | 0 |
| REUSE | 8 | 5 | 3 | 0 | 0 |
| NFR | 6 | 4 | 2 | 0 | 0 |
| PRIN | 5 | 3 | 2 | 0 | 0 |
| SOA | 1 | 0 | 1 | 0 | 0 |
| API | 21 | 14 | 2 | 0 | 5 |
| CODE | 25 | 16 | 6 | 2 | 1 |
| ARCH | 25 | 17 | 4 | 2 | 2 |
| DATA | 28 | 17 | 4 | 3 | 4 |
| SEC | 10 | 5 | 2 | 0 | 3 |
| OPS | 6 | 2 | 0 | 1 | 3 |
| OWASP | 3 | 1 | 1 | 1 | 0 |
| UX | 1 | 0 | 0 | 0 | 1 |
| SIMPL | 1 | 0 | 0 | 0 | 1 |

**Five most important findings**

1. `REUSE.md` overstates the contract test. `OperationsContractTest` only compares two copies of `openapi-decided.yaml` and the `Operations` table. It does not check Spring MVC, the nginx proxy map or the published contract (REUSE.md:25,35 vs OperationsContractTest.java:20-36). `REUSE.md` also claims an "anti-corruption adapter" pattern that does not exist.
2. The delivered CDM and decided API have drifted. `DATA-26` and `DATA-29` are MUST and not met; the CDM is an unchanged snapshot while the decided API and glossary add `createdBy`, `latestActiveVersion`, drop search classes and change warning codes. Neither is listed in `DEVIATIONS.md`.
3. Security and audit logging are thin. The backend has only two `LOG.error` lines (ApiExceptionHandler:36,64), no logs for login failures, 401/403, status changes or admin changes. `OWT-A09`, `OWASP-10` and `CODE-20` are not met; `DEVIATIONS.md` only mentions platform alerting.
4. Configuration is baked into the UI image. The bundle contains `http://localhost:8193` (ui/src/auth.ts:4 and `ui/dist/assets`), and the realm hard-codes `http://localhost:4433` redirects (keycloak/simpl.json:23-24). `NFR-11` and `MACH-07` are partly met.
5. The decided contract has a malformed `Retry-After` header schema: `type:` contains an object instead of `integer` (docs/openapi-decided.yaml:1383-1390). The contract test compares copies and cannot catch this.

## 2. Verdicts

### DDD

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| DDD-03 | MUST | partly | docs/glossary.md has terms, all 8 CDM classes and all 29 schemas, but omits decided terms such as Deprecate, Warning code as a term, Vocabulary Hub, validation steps and UI screens. |
| DDD-14 | MUST | met | API uses glossary language only (docs/openapi-decided.yaml); cross-context translation is confined to token claims (TokenService:82-85) and RDF mapping (VocabularyStore). |

### MACH

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| MACH-01 | SHOULD | met | Separate backend, UI and store Dockerfiles and compose services; stack.sh scales `backend=2` independently. |
| MACH-02 | MUST | met | Only VocabularyStore calls Fuseki (VocabularyStore:87-97); UI and proxy use the API; no other store access. |
| MACH-03 | MUST | met | docs/openapi-decided.yaml covers 13 paths and 19 operations; Operations.java table and OperationsContractTest match operation ids and roles. |
| MACH-06 | SHOULD | met | docs/physical-model.md:30 conditional updates keep replicas stateless; state is in Fuseki; only derived JWK cache in TokenService:37-39. |
| MACH-07 | MUST | partly | Secrets and backend config come from env (stack.sh:20-29, application.yml); UI image bakes localhost:8193 (ui/src/auth.ts:4, ui/dist) and realm redirects are fixed to localhost:4433 (keycloak/simpl.json:23-24). |
| MACH-09 | SHOULD | met | Containers with healthchecks; graceful shutdown application.yml:3,13; stop_grace_period 40s (compose.yaml:94); two replicas proven. |

### MSV

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| MSV-02 | MUST | met | Single owner VocabularyStore; store on internal network with no host port (compose.yaml:28); docs/physical-model.md. |
| MSV-04 | MUST | not applicable | No events published or consumed; D45 pull-only; no Kafka or AsyncAPI. |
| MSV-06 | MUST | met | Store 2s connect, 10s read, 45s update, read retries 200/400ms (VocabularyStore:90,214,261,231-251); IdP 2s timeout and breaker (TokenService:52,161); 503 problems (Problems:214-243). |
| MSV-09 | MUST | met | X-Correlation-Id read, created and returned (ApiFilter:93-95,241); forwarded to store and IdP (StoreHttpClient:53-58, TokenService:167-174); JSON logs includeMdc (logback-spring.xml:4). |
| MSV-10 | SHOULD | met | JSON logs (logback-spring.xml:2-4); Prometheus request/error/duration metrics per operation (ApiFilter:57-69,173-186); /actuator/prometheus exposed (application.yml:25-30). |

### OWT

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OWT-A02 | MUST | met | Actuator only on management port with no host publication; nginx blocks /actuator (nginx.conf.template:43); CSP and security headers lines 26-29; generic problem errors. |
| OWT-A04 | MUST | not met | Plain HTTP throughout and no encryption at rest; D185 and DEVIATIONS.md record the deviation. Nimbus/JDK crypto is used for tokens and hashes. |
| OWT-A07 | MUST | partly | Signature, issuer, audience, expiry and not-before checked (TokenService:73-80); bearer tokens, no URL credentials; failed-token limiting absent (D164, DEVIATIONS.md). |
| OWT-A08 | MUST | met | OS packages checked by SHA-256 in Dockerfiles; images digest-pinned; backups verified by SHA-256 (store-restore.py:126-128); JSON read to JsonNode and Turtle validated, not code objects. |
| OWT-A09 | MUST | not met | Only two LOG.error calls (ApiExceptionHandler:36,64); no login-failure, access-denied or admin-change logging; alerting deferred to platform (D185). |
| OWT-A10 | MUST | met | Global handler and error valve; fail closed on tokens (TokenService); transactions and conditional writes (VocabularyStore:1097+); validation before store (VocabularyService:233); restore rollback (store-restore.py:186-221). |

### OWA

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OWA-API8 | SHOULD | partly | OpenAPI has https server and problem errors (openapi-decided.yaml:13-15,1372+); it states no CORS, allowed origins or security headers; headers exist only in nginx.conf.template:26-29, no CORS per D126. |

### REUSE

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| REUSE-01 | MUST | met | Nimbus JWKSet, JWSVerifier and DefaultJWTClaimsVerifier (TokenService:73-80,139); Keycloak IdP; JDK MessageDigest; no own cryptography. Basic header built manually in StoreHttpClient:30-34. |
| REUSE-02 | SHOULD | partly | Jackson, Jena, java.net.URI, URLDecoder and N3 used; hand-written query parsing (StrictRequestWrapper:25-44), Turtle prefix token scan (ValidationService:183-228), query-link string building (Pagination:43-62) and Content-Disposition regex (ui/src/api.ts:82-84). |
| REUSE-03 | SHOULD | met | Fuseki TDB2, Keycloak and nginx reused (compose.yaml); no own store, queue or scheduler; Resilience4j circuit breaker is a library. |
| REUSE-04 | MUST | met | HTTP/OpenAPI, OIDC/OAuth2 (openapi-decided.yaml:16-17,1051), JSON, RFC 9457 problem+json and W3C traceparent; no own protocol or envelope. |
| REUSE-05 | SHOULD | met | REUSE.md has a row for every catalogue capability with reuse or reason (D17, D105, D131, D167, unavailable libraries). |
| REUSE-06 | SHOULD | partly | Patterns named in REUSE.md:20 and implemented (breaker, bulkhead, retry, conditional update); no location per pattern, and the claimed anti-corruption adapter does not exist in code or docs. |
| REUSE-07 | MUST | partly | REUSE.md is present and per-capability complete, but claims OperationsContractTest compares every parameter, limit and pattern and checks Spring MVC and the proxy map (REUSE.md:25,35). The test only compares two copies of openapi-decided.yaml and the Operations table (OperationsContractTest.java:20-36). |
| REUSE-09 | SHOULD | met | Extends via configuration and extension points (StoreHttpClient, ProblemErrorReportValve, PreservingLabelToNode); no vendored or patched library source; Fuseki image removes an unused jar and installs OS packages only. |

### NFR

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| NFR-05 | SHOULD | partly | Container cpus and mem_limit set for every service (compose.yaml:30,56,92,121,157); all queries have LIMIT; upload semaphore is 4 (ApiFilter:46). But JDK HttpClient default executors are unbounded (TokenService:52, VocabularyStore:90) and status/date sorts scan all matching rows (VocabularyStore:579-625; D188 open). |
| NFR-06 | MUST | met | RTO 30 min and RPO 24 h stated and restore tested (docs/QUALITY:53-59, docs/operations:9-35, operations-evidence 31.214s); 99.5% target appears in DEVIATIONS.md:18, availability marked not measured. |
| NFR-08 | SHOULD | met | JSON logs with traceId, correlationId and operationId; request, error and duration metrics per operation (ApiFilter:57-69,173-186); traceparent forwarded to store and IdP. |
| NFR-11 | SHOULD | partly | Images and most config env-based; UI bundle bakes localhost:8193 (ui/src/auth.ts:4, ui/dist) and realm redirects are localhost:4433 (keycloak/simpl.json:23-24); ops scripts assume compose project and paths. |
| NFR-12 | SHOULD | met | Load stated in docs/QUALITY:7-25 and docs/load-evidence.json (20 users, 10 consumers, 1000x20 versions, 20 reads/s, 1 write/s); two backends measured; state in store, replicas stateless (docs/physical-model:30). |
| NFR-13 | MUST | met | Q1 to Q6 measured or listed not measured with reason in docs/QUALITY with evidence JSON files; availability at line 59. |

### PRIN

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| PRIN-01 | MUST | partly | No unneeded framework, but the 1372-line VocabularyStore has many production-dead alternate methods (VocabularyStore:641,858,985,1030,1045,1057,1079,1369) and Problems.mutableIssues:316, exercised only by tests. |
| PRIN-02 | MUST | partly | Endpoints and settings trace to OpenAPI or decisions; the unused public store methods and Problems.mutableIssues do not trace to a need and are not listed in DEVIATIONS.md. |
| PRIN-03 | SHOULD | met | No interface with a single implementation; abstractions are framework extension points or shared helpers required by D84, D158 and D206. |
| PRIN-05 | MUST | met | Settings are env-configurable with defaults (application.yml, compose.yaml); fixed spec limits are constants; UI Keycloak URL is build-time configurable only (cross-ref NFR-11). |
| PRIN-06 | MUST | met | stack.sh generates local secrets and .env (stack.sh:17-30); application.yml and compose defaults exist; direct jar requires store passwords per D83 and D131. |

### SOA

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| SOA-05 | SHOULD | partly | 503 is documented on every secured operation but generic ("required dependency unavailable", openapi-decided.yaml:1372-1373); per-dependency behaviour is in D44, D134 and code, not per operation in the contract. |

### API

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| API-01 | MUST | partly | input/cdm/vocabulary-manager-be.md covers the entities and docs/glossary maps them; no updated CDM is delivered beside docs/openapi-decided.yaml and the CDM has stale points (D207). |
| API-02 | SHOULD | met | All 29 schemas and 8 CDM classes are mapped in docs/glossary; no unaccounted local business type redefinition against the UML CDM. |
| API-03 | SHOULD | met | Published OpenAPI is hand-written input; docs/openapi-decided.yaml is separate source; no springdoc or generator in pom.xml. |
| API-10 | SHOULD | partly | /vocabularies, /external-vocabularies and /versions are plural; the legacy /external-vocabulary/searches segment is singular (openapi-decided.yaml:817; D77). |
| API-11 | SHOULD | met | GET reads, POST creates or batch searches, PATCH updates, DELETE removes; methods fit actions. |
| API-15 | SHOULD | met | Property names use US English; no British spellings in docs/openapi-decided.yaml. |
| API-19 | SHOULD | met | Property names are business terms (name, namespaceUri, aliasUris, createdBy, latestVersionHref); no type-like names. |
| API-22 | SHOULD | met | Examples use realistic domain values (HealthcareVocabulary, DublinCoreTerms, dates, URIs); no 'string' or 'foo' placeholders. |
| API-28 | SHOULD | met | Paths classify into collections (/vocabularies, /external-vocabularies), documents (/{name}) and controllers (/searches, /content). |
| API-30 | SHOULD | met | Details at /vocabularies/{id} and /external-vocabularies/{name}; nested version document; content endpoints are sub-resources. |
| API-35 | SHOULD | met | UI fetch calls set Accept (ui/src/api.ts:46,67,81), TokenService:164 sets Accept, store Jena client sends Accept, health sets text/csv (VocabularyStore:1341). |
| API-49 | SHOULD | met | info.description states business purpose (openapi-decided.yaml:4); short and omits external vocabularies. |
| API-50 | SHOULD | met | Business identifier is `name` per glossary and API-55 exception; no id or code property. |
| API-51 | SHOULD | not applicable | No foreign-key or reference properties inside representations; links are href and contentHref. |
| API-54 | SHOULD | not applicable | No separate identifier schema types; `name` is an inline string business identifier. |
| API-55 | SHOULD | met | Standardised business identifier `name` used consistently (docs/glossary.md, schemas). |
| API-58 | SHOULD | met | sort, status, warning code, health status and issue `in` declare enums in docs/openapi-decided.yaml. |
| API-60 | SHOULD | met | All path parameters have required: true; query parameters are optional; no required query parameter exists. |
| API-62 | MUST | not applicable | No Kafka events or consumers; D45 pull-only. |
| API-79 | SHOULD | not applicable | No Kafka topics. |
| API-80 | SHOULD | not applicable | No shared dev cluster topics. |

### CODE

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| CODE-06 | MUST | met | Methods are largely single-purpose; long SPARQL builders each implement one store operation; no joined-name methods. |
| CODE-09 | MUST | met | Similar blocks kept separate where behaviour differs (atomic vs transaction writes, vocabulary vs version status), not merged behind flags. |
| CODE-11 | MUST | not met | Services depend on concrete classes (VocabularyController -> VocabularyService -> VocabularyStore, ValidationService, Pagination), no interfaces; D135 and DEVIATIONS.md. |
| CODE-14 | MUST | met | Identifiers are English throughout backend, UI and scripts. |
| CODE-15 | MUST | met | No source comments except English/URLs; all text English. |
| CODE-16 | MUST | partly | Names and small classes are clear, but VocabularyStore is 1372 lines mixing reads, writes and schema with long inline SPARQL and dead methods. |
| CODE-17 | MUST | met | Descriptive names outside loops and SPARQL bindings; no meaningless names. |
| CODE-20 | MUST | not met | Only two error logs (ApiExceptionHandler:36,64); exception message omitted; no business or audit logs; auth failures not logged. |
| CODE-21 | SHOULD | partly | Uses Logback + Logstash JSON (logback-spring.xml), not the Log4J wrapper format named in the rule; D105 deviation; wrapper page absent from sources. |
| CODE-24 | MUST | met | Only LOG.error is used; both paths are failures or config faults requiring investigation. |
| CODE-25 | SHOULD | met | No error-level logs for routine events; only store rejection and unhandled failure. |
| CODE-30 | SHOULD | met | MDC carries correlationId, traceId, operationId, userId, vocabularyName and version (ApiFilter:93-137); logback includeMdc true. |
| CODE-32 | SHOULD | met | Logs use token subject and store user; no email, token or form content (ApiFilter MDC, ApiExceptionHandler, logback). |
| CODE-33 | SHOULD | not applicable | Shared Simpl exception framework is not named or in sources; D104 chooses own ProblemException hierarchy. |
| CODE-34 | MUST | met | One @RestControllerAdvice, filter, ErrorController and Tomcat valve all emit problem+json consistently. |
| CODE-35 | MUST | met | Handler covers own ProblemException, StoreFailure/Jena/HTTP, MultipartException, NoHandler and generic Exception; filter and valve cover container errors. |
| CODE-36 | MUST | met | Every Problems factory carries status, title and detail and is mapped by Problems.response and ApiExceptionHandler. |
| CODE-44 | SHOULD | partly | Problem types are centralized string literals and factories in Problems (e.g. Problems:59,109), not an error-code enum; D104 says problem types are codes. |
| CODE-45 | SHOULD | partly | Backend has no host port and clients reach it via nginx; local proxy does no auth, backend enforces authn/authz (D17); no Spring Cloud Gateway config in build. |
| CODE-46 | SHOULD | met | Resilience4j circuit breakers wrap store calls (VocabularyStore:73-84) and key fetch (TokenService:53-61). |
| CODE-48 | SHOULD | met | Spring constructor and bean injection for collaborators and registry; no hard-coded service construction. |
| CODE-50 | SHOULD | met | Logback ConsoleAppender writes JSON to stdout (logback-spring.xml:2-4); collector itself is platform (D105). |
| CODE-52 | SHOULD | partly | JSON Logback format, not the common Simpl-Open format; D105 records deviation; format not in sources. |
| CODE-54 | MUST | met | Spotless/Google Java format and ESLint/Prettier/TS checks are configured and pass; code style is consistent. |
| CODE-55 | SHOULD | partly | Java Spotless and TS/Vue ESLint+Prettier configured; Python ops scripts and shell scripts have no linter or formatter config. |

### ARCH

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| ARCH-01 | SHOULD | met | Component owns its store and uses local products; API exposed to participants; no central ownership required. |
| ARCH-02 | MUST | met | Consumers depend only on published API and search/content operations; docs/logical-model shows SchemaManager via API. |
| ARCH-04 | SHOULD | met | Runtime dependencies are Fuseki and Keycloak only (compose.yaml); no outgoing agent calls. |
| ARCH-05 | SHOULD | met | Schemas use business terms and expose no database or framework details (docs/openapi-decided.yaml). |
| ARCH-07 | MUST | partly | Two backend replicas proven (stack.sh --scale backend=2; runtime-evidence 42/44); single Fuseki and Keycloak containers remain single points of failure. |
| ARCH-08 | SHOULD | met | LICENSE EUPL 1.2; open OpenAPI and open-source stack; no proprietary claims. |
| ARCH-09 | SHOULD | met | No vendor or cloud SDK; Fuseki, Keycloak, nginx and Vue are open source. |
| ARCH-11 | SHOULD | met | Generic search and content APIs usable by other services; relations to SchemaManager in docs/logical-model. |
| ARCH-13 | SHOULD | met | docs/glossary and logical-model identify SchemaManager consumer; OpenAPI gives interface; no participant internals assumed. |
| ARCH-14 | SHOULD | met | CPU and memory are env-overridable compose variables with defaults (compose.yaml:30-31,92-93); no Helm chart but vertical resources configurable (D98/D202). |
| ARCH-17 | MUST | not met | Plain HTTP in the local stack and no encryption at rest; D185 and DEVIATIONS.md record the deviation. Access control and secret handling are present. |
| ARCH-18 | MUST | partly | Parameterized SPARQL, validation, transactions, SHA-256 and backup checksums; transport integrity absent because plain HTTP (D185). |
| ARCH-19 | MUST | partly | Backup and restore tested at 31.214s; RTO/RPO documented; single store instance and availability unmeasured (docs/QUALITY:59, D191). |
| ARCH-20 | MUST | partly | createdBy marked as personal data and kept out of logs (docs/logical-model, D80/D165); stored and transmitted unencrypted locally (D185). |
| ARCH-22 | SHOULD | not met | No service registry or catalogue registration entry delivered; only local docs and OpenAPI. |
| ARCH-23 | SHOULD | met | docs/final-report, docs/glossary, docs/operations and OpenAPI describe business purpose and technical interface. |
| ARCH-24 | SHOULD | met | Separate backend, UI and store Dockerfiles and compose services; each image builds independently; no pipeline or Helm in factory profile. |
| ARCH-25 | SHOULD | met | One business capability, vocabulary management; docs/final-report and traceability. |
| ARCH-26 | SHOULD | met | Only VocabularyStore accesses Fuseki; no shared database; SchemaManager uses API. |
| ARCH-27 | SHOULD | not applicable | D45 decides pull-only, no events; adding events would be over-engineering. |
| ARCH-28 | SHOULD | not applicable | No long-running non-answer interactions; API operations are synchronous, backup and compaction are offline scripts. |
| ARCH-30 | SHOULD | met | Viewer/admin roles and store reader/updater/admin users with minimal grants (fuseki-shiro.ini); compaction admin only (operations-evidence). |
| ARCH-31 | SHOULD | met | Network segmentation, nginx CSP/headers, backend token and role checks, store Basic auth. |
| ARCH-33 | SHOULD | met | Read retries 200/400ms (VocabularyStore:231-251), conditional write retries 50..800ms with jitter (VocabularyService:370-379); key fetch no retry by D44. |
| ARCH-34 | SHOULD | met | Resilience4j breakers with D103 thresholds for store and IdP (VocabularyStore:73-84, TokenService:53-61). |

### DATA

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| DATA-01 | SHOULD | met | input/cdm/vocabulary-manager-be.md exists; docs/logical-model.md scope traces to CDM. |
| DATA-02 | SHOULD | met | docs/logical-model.md has entities, attributes, identifiers, relations and diagram. |
| DATA-03 | SHOULD | met | docs/physical-model.md and physical-model.shacl.ttl describe the TDB2 store. |
| DATA-04 | SHOULD | partly | CDM mostly business, but includes API query wrappers VocabularySearch and ExternalVocabularySearch and rdfContent; build LDM excludes wrappers (D117). |
| DATA-05 | SHOULD | met | No UUIDs, database keys or passwords; createdBy is personal with business value; dates are business dates. |
| DATA-06 | SHOULD | met | CDM relationships are associations with verbs; no foreign-key attribute in CDM (build LDM adds vocabularyName as note). |
| DATA-07 | SHOULD | partly | CDM lists status values but warningCode still includes syntaxError and semanticError as warning values (input/cdm:135); build glossary uses correct closed set (D207 open). |
| DATA-08 | SHOULD | met | CDM associations labelled creates and manages, registers, has versions, deprecates, references and resolves. |
| DATA-09 | SHOULD | met | CDM mermaid classDiagram uses business noun classes. |
| DATA-10 | SHOULD | met | Build LDM uses general business types (Name, Text, UtcDateTime, Turtle, VocabularyStatus); CDM has no physical int or varchar types. |
| DATA-11 | SHOULD | met | No technical boolean flags; status is a business value set. |
| DATA-12 | SHOULD | not met | creationDate and lastUpdateDate are generic timestamps, not event-named; D117/D207 keep decided names and DEVIATIONS.md records DATA-12. |
| DATA-13 | SHOULD | met | Both association multiplicities shown in CDM and LDM diagrams. |
| DATA-14 | SHOULD | partly | Build LDM excludes VocabularySearch and ExternalVocabularySearch as API wrappers (D117); input CDM still lists them as owned classes (input/cdm:96-100). |
| DATA-15 | SHOULD | met | CDM concepts are business concepts; rdfContent is vocabulary content; query wrappers excluded from build LDM. |
| DATA-16 | SHOULD | met | No duplicate attribute or relationship in CDM; note LDM carries vocabularyName plus relation. |
| DATA-17 | SHOULD | met | docs/logical-model.md contains a mermaid classDiagram. |
| DATA-19 | SHOULD | met | LDM table has typed attributes and candidate identifier per entity. |
| DATA-20 | SHOULD | met | LDM classDiagram shows multiplicities at both ends. |
| DATA-21 | SHOULD | not applicable | No many-to-many association carrying its own data. |
| DATA-22 | SHOULD | not applicable | RDF/TDB2 store with no tables; physical model is RDF records, predicates and SHACL, not UML tables. |
| DATA-23 | SHOULD | not applicable | No relational columns or tables; RDF predicates and SHACL literal types documented. |
| DATA-24 | SHOULD | not applicable | RDF uses subject IRIs; record identifiers and predicate relations documented; no PK/FK tables. |
| DATA-25 | SHOULD | partly | docs/physical-model.md:30 declares only TDB2 standard triple indexes; no sort-key index; D188 open in DEVIATIONS.md. |
| DATA-26 | MUST | not met | Decided domain and API add createdBy and latestActiveVersion, remove vocabulary description and search classes, and change warning codes; input CDM unchanged; differences only documented in docs/logical-model and D207, not in DEVIATIONS.md. |
| DATA-27 | MUST | met | docs/openapi-decided.yaml carries D79 changes (createdBy, validationWarnings, 401/403, int32, limits, extra formats); docs/glossary updated. |
| DATA-28 | MUST | met | docs/glossary, logical-model, physical-model, traceability and THREATS updated for changed model. |
| DATA-29 | MUST | not met | CDM snapshot and published OpenAPI are separate pins (D2/D39) and the decided contract is another copy in docs; no single versioned source and CDM not updated with decided API. |

### SEC

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| SEC-01 | MUST | met | THREATS.md STRIDE per operation group with mitigations; SECURITY-SCAN.md and design docs. |
| SEC-02 | MUST | not applicable | Secure Development Guideline document not in sources or input; cannot be checked. |
| SEC-07 | SHOULD | met | OpenIdConnect scheme points to Keycloak (openapi-decided.yaml:1051); backend verifies Keycloak tokens (TokenService); UI uses keycloak-js (ui/src/auth.ts); realm imported. |
| SEC-11 | SHOULD | partly | JSON logs to stdout (logback-spring.xml), but no ELK or collector shipping config; D105 and DEVIATIONS.md SEC-11. |
| SEC-12 | SHOULD | partly | Per-operation x-roles (openapi-decided.yaml:131+) enforced in backend (ApiFilter:128-137); no Spring Cloud Gateway routes; D17 local backend auth, production gateway per REUSE.md. |
| SEC-13 | SHOULD | not applicable | No Tier 2 operations or gateway in this component. |
| SEC-15 | SHOULD | not applicable | No agent-to-agent calls; only Fuseki and Keycloak internal calls; SEC-15 to SEC-21 scope note. |
| SEC-22 | SHOULD | met | Keycloak admin and Fuseki admin are technical accounts from env (compose.yaml:44, scripts/fuseki.py); no personal admin accounts. |
| SEC-23 | SHOULD | met | Realm roles GA_VOCABULARY_* and Fuseki shiro roles reader/updater/admin (fuseki-shiro.ini); rights via roles. |
| SEC-X01 | MUST | met | Inbound bearer never forwarded; StoreHttpClient sets own Basic credential (StoreHttpClient:30-58); separate read and update passwords; missing env password fails startup (application.yml:42,44 no defaults; D83). |

### OPS

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OPS-01 | SHOULD | met | No OVH or managed service references; local Fuseki, Keycloak and nginx in compose.yaml. |
| OPS-02 | SHOULD | met | All tests and load scripts create synthetic Turtle and names (scripts/load_test.py:60-95, scripts/smoke.py:44-51); no production data. |
| OPS-03 | SHOULD | not applicable | No production-derived dataset used. |
| OPS-17 | SHOULD | not applicable | Factory build directory is not a git repository; no GitLab branch settings in scope. |
| OPS-29 | SHOULD | not applicable | No Helm or agent-level chart in this factory compose build; resource values are env-overridable in compose.yaml. |
| OPS-37 | MUST | not met | No pipeline file; D95/D187 provisional and in DEVIATIONS.md; stack.sh:60 skips tests and Spotless for image build (mvn verify run separately per QUALITY). |

### OWASP

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OWASP-01 | MUST | partly | Access control, token validation, parameterized SPARQL, validation, headers and dependency scan are good; crypto in transit/at rest and security event logging and monitoring are weak (D185; ApiExceptionHandler has only two error logs). |
| OWASP-05 | MUST | met | THREATS.md threat model with STRIDE per operation group and mitigations or decisions. |
| OWASP-10 | MUST | not met | Login failures, access denials and admin or status changes are not logged; only two generic error logs; alerting deferred D185; DEVIATIONS.md OWT-A09. |

### UX

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| UX-01 | MUST | not applicable | UX guidelines and Figma absent from sources (ui/UI-NOTES.md); decided semantics and accessibility implemented. |

### SIMPL

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| SIMPL-S01 | MUST | not applicable | No Tier 2 participant channel in this build. |

## 3. Disagreements with the build's own documents

- **REUSE-07 and REUSE-06:** REUSE.md says `OperationsContractTest` checks Spring MVC, the proxy map and OpenAPI, and that the published contract is the comparison source, but it only compares two copies of `openapi-decided.yaml` and the `Operations` table. REUSE.md also lists an anti-corruption adapter pattern that no code or doc implements.
- **DATA-26 and DATA-29:** the build treats CDM differences as owner questions under D2 and D207 and does not list DATA-26 or DATA-29 in `DEVIATIONS.md`. Both are MUST and not met.
- **OWT-A09, OWASP-10 and CODE-20:** `DEVIATIONS.md` records only platform alerting under D185 for OWT-A09. The backend also does not log security-relevant events, and CODE-20 is not listed; `docs/QUALITY.md` overstates the logging evidence.
- **MACH-07 and NFR-11:** the build presents configuration as environment-driven, but the UI bundle contains `localhost:8193` and the realm hard-codes `localhost:4433` redirect URIs.
- **ARCH-07 and ARCH-19:** the build reports two healthy backends and recovery evidence, but the single Fuseki and Keycloak containers are not recorded as single points of failure; availability is only marked unmeasured.
- **CODE-55:** QUALITY reports Java, UI lint and format checks, but Python and shell scripts have no lint or format rules and this gap is not noted.
- **OpenAPI defect:** the malformed `Retry-After` schema in `docs/openapi-decided.yaml:1383-1390` is not reported. The contract test cannot catch it because it compares copies.
- **Other direction, DATA-10:** `DEVIATIONS.md` lists DATA-10 as a deviation, but the build LDM uses general business types and the CDM has no physical int or varchar types, so DATA-10 is met in the delivered model.
- **Other direction, OWT-A07:** the build treats the whole rule as a deviation; signature, issuer, audience, expiry and no-URL-credential checks are met, so only the failure-limiting part is missing.

## 4. Findings for the next run

- Decide whether the build must update the CDM or deliver it as a mapped overlay. Either allow a delivered updated CDM versioned with the API, or mark DATA-26 and DATA-29 not applicable to a frozen CDM input. Do not leave MUST rules silently unmet.
- Require `REUSE.md` claims to be verifiable: add a pattern-to-location table, remove the anti-corruption claim, and add a real test that compares Spring MVC mappings, the nginx proxy map and `openapi-decided.yaml` with the published contract.
- Add OpenAPI schema validation to the finish line and fix the malformed `Retry-After` header schema.
- Strengthen and align logging rules: require the backend to log authentication failures, denials and administrative or status changes with subject, operation and entity, or explicitly waive OWT-A09, OWASP-10 and CODE-20 with a decision.
- Make the UI Keycloak URL and realm redirect URIs runtime-configurable from mounted config or environment; state the same portability rule for the UI as for the backend.
- Clarify ARCH-07, ARCH-19 and ARCH-22 for a factory compose stack: state whether one Fuseki and Keycloak instance is accepted, or require replica or HA guidance, and whether registry registration is platform work.
- Require lint and format rules for every language in the repository, including Python operations scripts and shell scripts, or narrow CODE-55.
- Remove the dead alternative store methods and `Problems.mutableIssues`, or require a dead-code check in the build.
- Clarify OPS-37 and D95 for factory builds without pipelines, and clarify SOA-05 by stating per-operation dependencies in the contract or waiving it.
- Decide on DATA-12 timestamp naming and DATA-25 sort-key indexes, including fixing or waiving the open D188 list paging gap.
