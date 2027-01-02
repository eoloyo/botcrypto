# Design review

Stack checked live (all five containers up on the build profile; `/v1/health` answers UP, secured call answers 401 problem+json). Reviewer read-only. 160 rules with `check: review` and step 70 in scope.

## 1. In short

**Reviewed:** 160 rules. **MUST (58):** 43 met, 10 partly, 5 not applicable. **SHOULD (102):** 65 met, 21 partly, 16 not applicable. No MUST rule failed outright; the partly MUSTs trace to decisions D185, D164 and D135, which the factory owns.

| Prefix | MUST met / partly / N-A | SHOULD met / partly / N-A |
|---|---|---|
| DDD | 2 / 0 / 0 | - |
| MACH | 3 / 0 / 0 | 2 / 1 / 0 |
| MSV | 2 / 1 / 1 | 1 / 0 / 0 |
| OWT | 3 / 3 / 0 | - |
| OWA | - | 0 / 1 / 0 |
| REUSE | 3 / 0 / 0 | 4 / 1 / 0 |
| NFR | 2 / 0 / 0 | 4 / 0 / 0 |
| PRIN | 4 / 0 / 0 | 1 / 0 / 0 |
| SOA | - | 0 / 1 / 0 |
| API | 1 / 0 / 1 | 12 / 3 / 4 |
| CODE | 12 / 1 / 0 | 6 / 4 / 2 |
| ARCH | 4 / 2 / 0 | 15 / 1 / 3 |
| DATA | 2 / 2 / 0 | 16 / 7 / 1 |
| SEC | 2 / 0 / 1 | 2 / 2 / 3 |
| OPS | 1 / 0 / 0 | 2 / 0 / 3 |
| OWASP | 2 / 1 / 0 | - |
| UX | 0 / 0 / 1 | - |

**Five most important findings**

1. **Security events are not logged.** 401, 403, 413 and validation denials are answered without a log line (RequestPipelineFilter.java:315-319, GlobalExceptionHandler.java:26-30); they are only counted in `vm.api.errors` metrics. OWT-A09 / OWASP-10 rely on D185, but logging the event itself was never deferred, only alerting.
2. **Graceful shutdown claim is untrue in the compose file.** QUALITY.md says "compose stop_grace_period"; compose.yaml has none (grep confirms). Docker's default 10 s stop grace is shorter than the configured 20 s shutdown phase (application.yaml:17), so stop can SIGKILL during in-flight work. MACH-09, NFR-07 partly.
3. **Keycloak realm is one grant too open.** `vocabulary-manager-ui` has `directAccessGrantsEnabled: true` (keycloak/realm-simpl.json), but E1/E7 decide the password grant only for the test clients; no brute-force lockout on the realm (D164 covers the service side, not the IdP side).
4. **CDM not updated for decided domain changes.** D27 `createdBy` and D28 description-on-version are recorded as deltas ("to be added", glossary.md and architecture.md mapping table), the CDM still carries `InternalVocabulary.description`. DATA-26, DATA-29 partly.
5. **Docs drift on measured numbers.** Tests: README "370", QUALITY.md "379", BUILD-LOG "386"; JaCoCo: README 98.1 %, QUALITY 97.69 % line. One authoritative table needed.

## 2. Verdicts

Not applicable, with the reason: no Kafka, no Tier 2 channel, no Kubernetes/Helm chart or CI file in this build stage, and input documents that are absent (UX guideline, guideline doc, service registry).

### DDD

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| DDD-03 | MUST | met | docs/glossary.md: term table with one-line definitions, CDM class/API names and retired synonyms; both state tables of the CDM appear |
| DDD-14 | MUST | met | No other-context words in the API or code; Schema Manager stays an external actor (glossary, CDM); its consumers call the search and content operations, which speak the component's own language |

### MACH

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| MACH-01 | SHOULD | met | Each service has its own Dockerfile and build; stack.sh builds jar and UI, compose.yaml units are independent; store image is the product |
| MACH-02 | MUST | met | UI talks to `/v1` only (ui/src/api/client.ts); Fuseki on the internal network, no host port (compose.yaml:51); backend the only store client (shiro.ini roles) |
| MACH-03 | MUST | met | 19 operations served at OperationTable.java:38-95 match /v1/openapi.yaml (D87); searched by fuzzing against the served contract |
| MACH-06 | SHOULD | met | All state in Fuseki (Architecture); writes are conditional updates, scale-to-2 verified (BUILD-LOG); per-instance exceptions (upload slots D92, JWKS cache) decided |
| MACH-07 | MUST | met | Secrets in `.env`, created by stack.sh:20-47, never committed (.gitignore); every value from env (application.yaml:44-54); no credential hard-coded in code |
| MACH-09 | SHOULD | partly | Containers, replicable, healthy. Graceful: `server.shutdown: graceful`, lifecycle 20 s, but no `stop_grace_period` in compose, so the kill timer (10 s) undercuts the app phase |

### MSV

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| MSV-02 | MUST | met | One Fuseki dataset, one backend service class of users (vm-read/vm-update, fuseki/shiro.ini.template); UI and tests reach data only through the API |
| MSV-04 | MUST | not applicable | No events: D45 pull-only, no Kafka client in pom.xml |
| MSV-06 | MUST | met | FusekiClient.java:29-32 timeouts (2 s / 10 s / 45 s), reads retried with 200/400 ms backoff; caller sees 503 with Retry-After (Problems.java:169-178); JWKS 2 s with cooldown (RealmKeyProvider.java:31-32) |
| MSV-09 | MUST | partly | traceId + correlationId in every line (logback-spring.xml, TraceContextFilter.java:47-51), forwarded to store and JWKS (FusekiClient.java:140-147); but neither header is declared in openapi-decided.yaml, so the contract does not carry the id |
| MSV-10 | SHOULD | met | JSON logs with MDC (logback-spring.xml), per-operation Prometheus counters/timers registered at 0 (OperationMetrics.java:28-46, application.yaml:28-42) |

### OWT (OWASP Top 10 2025)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OWT-A02 | MUST | met | Actuator only on the unpublished management port (application.yaml:28-39, D67); no CORS anywhere (same-origin only); problem+json for every server rejection (WebConfig.java:79-130, `showReport/showServerInfo` false); TRACE never echoes |
| OWT-A04 | MUST | partly | Standard crypto only (SHA-256, Nimbus); secrets never in code or logs. TLS in transit and encryption at rest deferred to the platform by D185; plain HTTP local (build accepted risk), deviation recorded |
| OWT-A07 | MUST | partly | Tokens validated per call: signature, kid, issuer, audience, exp/nbf with clock skew 0 (TokenService.java:41-93); credentials only in the Authorization header; 401 everywhere. Repeated failures not limited: D164 defers to the gateway, deviation recorded |
| OWT-A08 | MUST | met | Uploads parsed as data by Jena RIOT, never deserialized to code objects; every image pinned by digest; stored content protected by SHA-256 plus write receipts; external registrations pass a syntax check before storage (D30) |
| OWT-A09 | MUST | partly | Repudiation data: `createdBy`, receipts, JSON logs with userId; no PII in logs (D80). But 401/403 and validation denials are not logged at all (only metrics); breach/monitoring signal rests on D185, which deferred alerting, not logging |
| OWT-A10 | MUST | met | Default deny (OperationTable, D84); every write one conditional store transaction with a receipt (VocabularyRepository.java:689-891); 4xx answers store nothing (D8); every error maps to problem+json |

### OWA (OWASP API Security)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OWA-API8 | SHOULD | partly | Server URL is https (openapi-decided.yaml:61); no verbose errors. But the contract does not state transport or header rules (no CORS/origins/security-headers section), and no CORS decision exists for the API; UI CSP (D123) covers only the UI |

### REUSE

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| REUSE-01 | MUST | met | Nimbus for JWT/JWKS (pom.xml), keycloak-js PKCE for the browser, Keycloak in a container, Jena, standard Basic auth to Fuseki; no own hashing or login code |
| REUSE-02 | SHOULD | met | Jena RIOT for Turtle, Jackson for JSON, logstash-logback for output, nginx for TLS-adjacent HTTP work. One regex scans prefix declarations for warning locations (TurtleDocument.java:33-35, D171) but never parses content |
| REUSE-03 | SHOULD | met | Store, identity provider are named products configured, not built; nginx as gateway-standin is a product; no own scheduler/queue |
| REUSE-04 | MUST | met | HTTP/OpenAPI, OAuth2 bearer, JSON, RFC 9457 problem+json with Belgif URNs (Problems.java); no custom auth header; correlation header is the only own header, traceparent is W3C |
| REUSE-05 | SHOULD | met | REUSE.md cites the catalogue per capability (identity-provider, rdf-store, ui-components, secrets, gateway) and gives reasons for everything else; catalogue-only builds of PostgreSQL/Kafka/MinIO avoided |
| REUSE-06 | SHOULD | met | Nine named patterns with locations (REUSE.md "Named patterns used"); each solves a real recurring problem (breaker, retry, conditional write, default deny, bounded health, upload semaphore). One entry, "Problem+json everywhere", is a decision, not a pattern, minor over-claim |
| REUSE-07 | MUST | met | REUSE.md rows cover every capability the decisions name; nothing the code uses is missing from it |
| REUSE-09 | SHOULD | partly | No vendored code; Tomcat pinned by property. The store image deletes one unused jar from the pinned base: recorded owner-approved deviation (DEVIATIONS.md, SECURITY-SCAN 3.4) |

### NFR

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| NFR-05 | SHOULD | met | LIMIT on every query (Sparql.withLimit; content reads capped by MAX_CHUNKS 100000, VocabularyRepository.java:42); bounded referenceCheck ONE query; metric maps bounded by the fixed table; upload semaphore 4; memory and CPU limits on all six services (compose.yaml deploy.limits) |
| NFR-06 | MUST | met | Q3: recovery point 24 h, recovery time 30 min; scripts/backup.sh, restore.sh (atomic replace with count check) and an example crontab; restore round trip and refusal path tested per QUALITY.md |
| NFR-08 | SHOULD | met | Structured JSON with correlation id; request/error/duration metrics per operation; traceparent and X-Correlation-Id forwarded to both dependencies (FusekiClient.java:140-147, RealmKeyProvider.java:142-149); no tracing backend (D94 deviation, recorded) |
| NFR-11 | SHOULD | met | Configuration only via env and files rendered per run (application.yaml env placeholders, stack.sh renders shiro.ini and nginx.conf); no host paths in images |
| NFR-12 | SHOULD | met | Design load stated in D99 (1000 vocabularies, 20 versions each, 20 reads/s + 1 write/s) and Q4; state-holding parts (upload slots) named |
| NFR-13 | MUST | met | QUALITY.md measures Q1 through Q6 (targets, numbers, verdicts) plus NFR-04/05/06/08 rows; load and accessibility numbers present; nothing with a target left unmeasured in the build's own report |

### PRIN

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| PRIN-01 | MUST | met | Small code: every nonobvious piece is decision-traced (operation table D84, valve D158, slots D92, chunks measured under D71/Q1); no layer or indirection without an owner |
| PRIN-02 | MUST | met | TRACEABILITY.md maps each story and decision to code and tests; endpoints = INTERFACES exactly. One stray unexplained artifact: ui/dummy-non-existing-folder/config.json, unreferenced by any build file |
| PRIN-03 | SHOULD | met | No single-implementation interfaces; the one abstraction (ProblemException base) has many uses; conscious D135 deviation for CODE-11 |
| PRIN-05 | MUST | met | Limits, ports, URLs from env with defaults (Compose, application.yaml); decided limits as constants is correct. The 8192-byte 414/431 thresholds are constants with a documented assumption, not settings, minor |
| PRIN-06 | MUST | met | `bash stack.sh up` needs no user input; it creates `.env`, renders configs, starts and waits; defaults match E1/E2/E4 |

### SOA

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| SOA-05 | SHOULD | partly | Reads keep answering 401/403/404 while the store is down (pipeline before the store), store-dependent ones answer 503 Retry-After; but the contract nowhere says which operation needs which dependency, and `/v1/health` answers DOWN/DEGRADED, not the operation dependency statement |

### API

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| API-01 | MUST | met | input/cdm/vocabulary-manager-be.md delivered for the served OpenAPI, with endpoint alignment sections; glossary binds the two |
| API-02 | SHOULD | partly | Schemas are local (the CDM is markdown, no mechanical reference); names and mappings align via the glossary; differences listed |
| API-03 | SHOULD | met | The published contract is input; the build transforms it with scripts/build-decided-openapi.py, spec-to-spec, never from code; no spec generator in pom.xml |
| API-10 | SHOULD | met | /vocabularies, /versions, /external-vocabularies, /searches all plural |
| API-11 | SHOULD | met | GET reads, POST creates (201 + Location), PATCH status, DELETE hard delete; POST for search and content by namespace is the decided controller form |
| API-15 | SHOULD | met | No British spellings in schema names or UI property names (grep clean) |
| API-19 | SHOULD | met | contentHref, latestVersionHref, validationWarnings: business meanings; no type/format names |
| API-22 | SHOULD | met | Realistic examples throughout (HealthcareVocabulary, dates, URNs); no "string"/"foo" placeholders |
| API-28 | SHOULD | met | Documents (/vocabularies/{name}), collections, controllers (/searches, /content) |
| API-30 | SHOULD | partly | Most details sit at /resources/{id}; vocabulary content sits at /content/{name}, not /vocabularies/{name}/content, because the published contract and INTERFACES.md fix the path (D79) |
| API-35 | SHOULD | met | ui client sets Accept per request (client.ts:88); backend clients set Accept on every call (FusekiClient.java:137, RealmKeyProvider.java:140) |
| API-49 | SHOULD | met | info.description opens with the business purpose; the rest is the decided-change list, acceptable |
| API-50 | SHOULD | partly | Identity property is `name` (a business identifier) with href links, not `id`/`code`; consistent with API-55's reasoning, documented in the glossary, so a deliberate, defensible deviation |
| API-51 | SHOULD | met | Relations named after the relation: latestVersionHref, contentHref, aliasUris |
| API-54 | SHOULD | not applicable | No identifier schema types; identity is the validated name string |
| API-55 | SHOULD | not applicable | No standardised business identifier name applies here |
| API-58 | SHOULD | met | Five enums in the contract; status and sort values re-checked in code |
| API-60 | SHOULD | met | required: true present where the contract requires; body rules enforced beyond the contract |
| API-62 | MUST | not applicable | No Kafka producer or consumer in the build (D45) |
| API-79 | SHOULD | not applicable | No topics |
| API-80 | SHOULD | not applicable | No topics |

### CODE

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| CODE-06 | MUST | met | Methods single-purpose; the 500-line VocabularyService splits into read/create/status/search blocks |
| CODE-09 | MUST | met | No flag-switched merged methods; Accept/Content-Type handling are separate functions |
| CODE-11 | MUST | partly | Concrete collaborators everywhere; D135 records the deviation (no own interfaces for single implementations) |
| CODE-14 | MUST | met | All identifiers English |
| CODE-15 | MUST | met | All comments English |
| CODE-16 | MUST | met | Readable, commented decisions at each nontrivial point |
| CODE-17 | MUST | met | Descriptive names; no single-letter names outside loops |
| CODE-20 | MUST | met | Error paths log what failed with ids in MDC (vocabularyName, version, operationId); unhandled errors logged with cause (GlobalExceptionHandler.java:63) |
| CODE-21 | SHOULD | partly | logstash-logback JSON instead of the Log4J wrapper; D105 records it because the wrapper is not in the build input |
| CODE-24 | MUST | met | Info for facts (RealmKeyProvider), warn for recoverable store outage, error only for unhandled and store 5xx |
| CODE-25 | SHOULD | met | `log.error` only on unhandled exceptions and unexpected store status |
| CODE-30 | SHOULD | met | MDC fields traceId, correlationId, operationId, vocabularyName, version, userId as separate JSON fields (logback includeMdc) |
| CODE-32 | SHOULD | met | userId is the token subject, never email or token; no other PII in logs (D80) |
| CODE-33 | SHOULD | not applicable | The shared Simpl exception framework is not in the build input; the build's own ProblemException base is consistently used, deviation not recorded (small gap) |
| CODE-34 | MUST | met | One @RestControllerAdvice plus the filter plus the valve; three entry points all produce problem+json, one style |
| CODE-35 | MUST | met | Architecture exceptions via ProblemErrorReportValve, framework exceptions via handler, third-party (multipart overflow, store status via FusekiClient) mapped |
| CODE-36 | MUST | met | Every problem has decided type, title, detail and headers (Problems.java, api-notes error table) |
| CODE-44 | SHOULD | partly | Error types are URN constants (BELGIF/SIMPL + names), not an enum per error category; acceptable but not the named pattern |
| CODE-45 | SHOULD | not applicable | No gateway in the local build; D17 decides the service checks itself, production gateway is the platform |
| CODE-46 | SHOULD | met | resilience4j breaker around store calls and JWKS fetch (ResilienceConfig.java) |
| CODE-48 | SHOULD | met | All beans constructor-injected; no hard-coded wiring |
| CODE-50 | SHOULD | met | JSON to stdout, the collector's form |
| CODE-52 | SHOULD | partly | Format is the build's own JSON (D96), not the common Simpl log format; D105 records the deviation |
| CODE-54 | MUST | met | The documented CODE rules are followed; nothing contradicts the guideline set present |
| CODE-55 | SHOULD | partly | Java (Spotless/Palantir), TS (ESLint + Prettier in `npm run build`) covered; shell and python scripts unlinted |

### ARCH

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| ARCH-01 | SHOULD | met | Only dependencies are Fuseki and Keycloak; no catalogue ownership hidden in the component |
| ARCH-02 | MUST | met | Consumers depend only on the published API; store and realm are internal (compose network) |
| ARCH-04 | SHOULD | met | Two runtime dependencies, both required by the stories; nothing extra |
| ARCH-05 | SHOULD | met | API schemas use business names (glossary); no Fuseki or Spring details leak (receipts and chunks are internal, not in the API) |
| ARCH-07 | MUST | met | Backend replicas documented and verified scaled to two (D102, BUILD-LOG); compose replicas default 1 with a recorded reason (D92) |
| ARCH-08 | SHOULD | met | EUPL LICENSE, open contract, no proprietary spec |
| ARCH-09 | SHOULD | met | No vendor SDKs; Jena, Tomcat, nginx, Keycloak |
| ARCH-11 | SHOULD | met | The search and content operations exist precisely for the second consumer (Schema Manager, D1) |
| ARCH-13 | SHOULD | met | README and architecture describe protocols and contracts, no participant internals |
| ARCH-14 | SHOULD | met | Per-service CPU and memory limits overridable via env keys (BACKEND_CPUS etc.) |
| ARCH-17 | MUST | partly | Access control, secrets and log hygiene fine; TLS in transit deferred by D185 |
| ARCH-18 | MUST | partly | Validation, conditional transactions, hashes and receipts; transport integrity deferred by D185 |
| ARCH-19 | MUST | met | Backup/restore tested, replicable backend, health gating of startup |
| ARCH-20 | MUST | met | Only the creator email/name stored (D27), nothing personal logged, minimal CDM |
| ARCH-22 | SHOULD | not applicable | No service registry in the build input |
| ARCH-23 | SHOULD | met | info.description + README + docs/api-notes.md |
| ARCH-24 | SHOULD | partly | Own images per component; but no pipeline or Helm chart is delivered in this stage, the engine owns the pipeline |
| ARCH-25 | SHOULD | met | One capability: vocabulary management, end to end |
| ARCH-26 | SHOULD | met | One store, one service; UI has no store access |
| ARCH-27 | SHOULD | not applicable | No events decided (D45 read-through design) |
| ARCH-28 | SHOULD | not applicable | No long-running work; all work synchronous by decision |
| ARCH-30 | SHOULD | met | Roles per operation (OperationTable), separate store users, unprivileged container users (uid 9008) |
| ARCH-31 | SHOULD | met | Layers: nginx limits, firewall, token+role, body and shape checks, store auth |
| ARCH-33 | SHOULD | met | Read retries with backoff; write retries as bounded conditional re-checks (D82, D157) |
| ARCH-34 | SHOULD | met | resilience4j breaker for store and keys, state exported as a metric |

### DATA

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| DATA-01 | SHOULD | met | input/cdm/vocabulary-manager-be.md |
| DATA-02 | SHOULD | partly | docs/architecture.md maps CDM class to store representation; no separate UML LDM diagram |
| DATA-03 | SHOULD | partly | Store layout documented in prose and table; no PDM artifact (defensible for a triple store, still not a PDM) |
| DATA-04 | SHOULD | met | Business terms; status, versions, registration |
| DATA-05 | SHOULD | met | No uuid, db keys, or audit fields in the CDM |
| DATA-06 | SHOULD | partly | `latestVersion` sits as an attribute beside the has-versions association; used as a business value by the decisions (D5), defensible |
| DATA-07 | SHOULD | met | Status sets and warning codes enumerated |
| DATA-08 | SHOULD | met | Labels: "creates and manages", "registers", "has versions", "references" |
| DATA-09 | SHOULD | met | UML class diagram, noun names |
| DATA-10 | SHOULD | met | No physical types |
| DATA-11 | SHOULD | met | No boolean flags |
| DATA-12 | SHOULD | met | creationDate/lastUpdateDate as business events; warnings computed, not stored |
| DATA-13 | SHOULD | met | Multiplicities at both ends of every association |
| DATA-14 | SHOULD | partly | VocabularySearch and ExternalVocabularySearch hold `items`/`namespaceUris`, request mechanics; the glossary flags "to be marked as a query" |
| DATA-15 | SHOULD | met | Clean split; receipts and chunks live only in the build's model documentation |
| DATA-16 | SHOULD | met | No duplicated attributes |
| DATA-17 | SHOULD | partly | LDM delivered as a table, not a UML class diagram |
| DATA-19 | SHOULD | partly | Keys (IRIs) and attribute values documented; no declared UML candidate-key notation |
| DATA-20 | SHOULD | met | Multiplicities intact in the mapping; store cardinalities visible in the write guards |
| DATA-21 | SHOULD | not applicable | No many-to-many association with its own data; aliases resolved to explicit nodes |
| DATA-22 | SHOULD | partly | No class-per-table PDM; the store layout is the substitute |
| DATA-23 | SHOULD | met | Store attributes with their typed representations documented |
| DATA-24 | SHOULD | met | Keys named (urn:vm:vocabulary:..., uriKey) and enforced by the guards |
| DATA-25 | SHOULD | met | Indexing is Fuseki TDB2 product behaviour; the build avoids index-hostile queries (measurement-driven) |
| DATA-26 | MUST | partly | The CDM still shows description on the vocabulary and lacks createdBy; both deltas documented in glossary ("to be added") and architecture, not folded back into the CDM |
| DATA-27 | MUST | met | openapi-decided.yaml and fuzz-known.yaml carry every decided change (D79, D211, D212) |
| DATA-28 | MUST | met | Glossary, api-notes, architecture updated in the same round (BUILD-LOG) |
| DATA-29 | MUST | partly | CDM sits in input, the contract in the build repo; the glossary is the de facto one source of truth, but they are not versioned together |

### SEC

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| SEC-01 | MUST | met | THREATS.md: STRIDE per operation group, mitigation or decision per threat, delivered during design (D186) |
| SEC-02 | MUST | not applicable | Guideline document not in the build input; nothing contradicts it |
| SEC-07 | SHOULD | met | oauth2 scheme declared, D40 decides OIDC via Keycloak; backend validates realm tokens with issuer and audience (TokenService) |
| SEC-11 | SHOULD | partly | JSON on stdout; no ELK shipping in the local stack, D105 records it |
| SEC-12 | SHOULD | not applicable | No Tier 1 gateway rules in this build stage; D17 records the stand-in |
| SEC-13 | SHOULD | not applicable | No Tier 2 operations here |
| SEC-15 | SHOULD | not applicable | No agent-to-agent HTTP calls |
| SEC-22 | SHOULD | partly | Technical accounts used (Keycloak bootstrap admin from .env, three store users); realm users of E1 are the test personas, so install docs partly cover this |
| SEC-23 | SHOULD | met | Rights at roles: GA_VOCABULARY_ADMIN/VIEWER realm roles, store/updater/admin roles in Shiro |
| SEC-X01 | MUST | met | Outgoing channels have their own credentials (vm-read, vm-update); bearer tokens never sent outbound; no `${OUT:${IN}}` fallback anywhere |

### OPS

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OPS-01 | SHOULD | met | No OVH managed service references |
| OPS-02 | SHOULD | met | Test fixtures synthetic (example.com users, generated files) |
| OPS-03 | SHOULD | not applicable | No production-derived dataset in this build |
| OPS-17 | SHOULD | not applicable | No Git repository or GitLab project in this stage |
| OPS-29 | SHOULD | not applicable | No agent-level Helm chart in this build stage |
| OPS-37 | MUST | met | Spotless, JaCoCo gate, ESLint, Prettier all fail the build; present from the built state of the repo |

### OWASP (authored set)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OWASP-01 | MUST | met | The concrete OWASP rules above are met or recorded deviations |
| OWASP-05 | MUST | met | THREATS.md exists with mitigations (D186) |
| OWASP-10 | MUST | partly | Denials and validation failures counted in Prometheus, not logged; D185 defers the alert path |

### UX

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| UX-01 | MUST | not applicable | Established UX guidelines not in the build input; UI built on PrimeVue unstyled plus Tailwind per E6/D167 |

### SEC / SIMPL extra

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| SIMPL-S01 | MUST | not applicable | No Tier 2 channel exists in this build; no stand-in key is used |

## 3. Disagreements with the build's own documents

- **QUALITY.md claims a `stop_grace_period` in compose.yaml. It is not there.** Spring-side graceful shutdown is configured, but the container-level grace period QUALITY cites is missing. Not met as claimed; MACH-09 partly and finding 2.
- **QUALITY.md vs README vs BUILD-LOG disagree on measured numbers** (test counts 370/379/386, coverage). The build presents one of these as truth; all three cannot be.
- **The build reports OWT-A09 covered by D185.** D185 defers alerting to the platform, but the rule also asks for the events to be logged here at all; logging was achievable and was not done. I judge partly where the deviation record implies the rule is fully deferred.
- **DEVIATIONS.md omits unmeetable rules that are no one's decision:** CODE-33 (shared exception framework absent from input) and, arguably, SEC-12/13/SEC-15/ARCH-22 are fine as not applicable, but CODE-33 is a SHOULD the build silently replaces with its own hierarchy.
- **The other way round:** DEVIATIONS.md treats the 8192-byte 414/431 thresholds and per-instance upload slots as deviations or assumptions when they are neither, the decisions genuinely leave those open; those notes are over-cautious, and I agree with the behaviour itself.

## 4. Findings for the next run

1. **Add a decision: security events get log lines.** 401, 403, 413 and validation refusals logged at warn/info with correlation id and operation, even though alerting stays on the platform. One line of rule text fixes OWT-A09 and OWASP-10 without touching D185.
2. **Set `stop_grace_period` per backend in the next brief**, equal to or above the 20 s shutdown phase, or lower the phase. Then QUALITY can state the claim truthfully.
3. **Decide the Keycloak grants and lockout.** State in E1/E7 that only the test clients carry the password grant, and name who configures realm brute-force protection; today `vocabulary-manager-ui` accepts the password flow and the realm has no failure lockout.
4. **Name the owner and the timing of CDM updates.** When a decision changes a class or moves an attribute, the CDM delta should be folded in at the next step, not parked as "to be added"; this closes DATA-26 and lets CDM and API version together (DATA-29).
5. **Soften or scope the API rules that the published contract contradicts** (API-30 content path, API-50 id naming, CODE-44 enum, CODE-52 log format). Otherwise every build either violates them or records boilerplate deviations.
6. **Require one measured-numbers table** (tests, coverage, scan counts) as a build deliverable so README, QUALITY.md and BUILD-LOG cannot drift.
7. **Consider declaring the dependency statement in the contract** (SOA-05): which operations need the store and which keep answering when it is down. The behaviour exists; the contract does not say it.
