# Design review

Scope: all 160 rules in `input/rules.json` with `check: review` and step 70, grouped by prefix. I read the code, config, Dockerfiles, compose file, scripts and docs first, formed verdicts, and only then opened `DEVIATIONS.md`, `REUSE.md` and `QUALITY.md`.

## 1. In short

- 160 rules reviewed (58 MUST, 102 SHOULD).
- MUST: 42 met, 12 partly, 1 not met, 3 not applicable.
- SHOULD: 72 met, 9 partly, 6 not met, 15 not applicable.
- Totals: 114 met, 21 partly, 7 not met, 18 not applicable, by prefix:

| Prefix | Rules | Met | Partly | Not met | N/A |
|---|---|---|---|---|---|
| API | 21 | 16 | 1 | 0 | 4 |
| ARCH | 25 | 19 | 5 | 0 | 1 |
| CODE | 25 | 18 | 4 | 3 | 0 |
| DATA | 28 | 19 | 3 | 1 | 5 |
| DDD | 2 | 2 | 0 | 0 | 0 |
| MACH | 6 | 6 | 0 | 0 | 0 |
| MSV | 5 | 4 | 0 | 0 | 1 |
| NFR | 6 | 6 | 0 | 0 | 0 |
| OPS | 6 | 2 | 1 | 0 | 3 |
| OWA | 1 | 0 | 1 | 0 | 0 |
| OWASP | 3 | 1 | 2 | 0 | 0 |
| OWT | 6 | 3 | 3 | 0 | 0 |
| PRIN | 5 | 5 | 0 | 0 | 0 |
| REUSE | 8 | 7 | 0 | 0 | 0 |
| SEC | 10 | 5 | 0 | 2 | 3 |
| SIMPL | 1 | 0 | 0 | 0 | 1 |
| SOA | 1 | 1 | 0 | 0 | 0 |
| UX | 1 | 0 | 1 | 0 | 0 |

Five most important findings:

1. SEC-X01 (MUST) not met and not recorded anywhere: a missing store credential does not stop the component at start-up. `AppProperties.java:53` defaults an absent `STORE_UPDATE_PASSWORD` to empty, and `StoreClient.java:51` builds the Basic header from it; every store call then fails with 500 at runtime.
2. ARCH-07 (MUST, no single point of failure): only the backend scales to two instances. The Fuseki store and Keycloak are single containers with no HA story; the docs never state this gap.
3. The logical data model has no diagram. D87 asks for tables plus one diagram, and DATA-17 (SHOULD) asks for a class diagram. `docs/logical-data-model.md` is tables only.
4. Security logs are thinner than claimed: `ProblemAdvice.java` (`handleUnexpected`) logs only the exception class simple name, no message or stack, so a 500 cannot be diagnosed from logs alone (CODE-20 partly). The gateway authorisation rules SEC-12/13 are neither implemented nor listed as deviations.
5. `QueryParams.java` (137 lines) is a hand-written parser and encoder for the standard URL query format, with no row in REUSE.md per D93; the rule REUSE-02 and the D93 record requirement both touch it.

Strong points: reuse is genuinely broad and honestly recorded; every store query is bounded with LIMIT and ORDER BY; container limits match D202; graceful shutdown, liveness, readiness and metrics are all in place; the operation table is backed by a build test against openapi-decided.yaml (`ApiIntegrationTest.java:865`); THREATS.md is a real STRIDE model; coverage and scan numbers check out against the artefacts.

## 2. Verdicts

### API (21 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| API-01 | MUST | met | `docs/openapi-decided.yaml` served at `/v1/openapi.yaml` (OpenApiController.java:17); CDM mapping in logical-data-model.md and glossary.md |
| API-02 | SHOULD | met | Every wire schema traced to a CDM class in docs/logical-data-model.md tables |
| API-03 | SHOULD | met | Published contract is handwritten input; decided contract is generated from it by ops/generate-openapi-decided.py, not from code |
| API-10 | SHOULD | met | Plural resources /vocabularies, /versions, /external-vocabularies; singular `external-vocabulary/searches` is the published path |
| API-11 | SHOULD | met | GET reads, POST creates, PATCH updates, DELETE removes (api-notes.md table) |
| API-15 | SHOULD | met | Property names are American English (description, changelog, pageSize) |
| API-19 | SHOULD | met | Business names: status, latestVersion, createdBy, validationWarnings |
| API-22 | SHOULD | met | 110 example values; no 'string' or 'foo' placeholders found |
| API-28 | SHOULD | met | Documents (/vocabularies/{name}) and collections, controller ops /searches |
| API-30 | SHOULD | met | Details at /vocabularies/{vocabularyName}/versions/{version} |
| API-35 | SHOULD | partly | ui/src/api.ts sends Accept only on the two turtle downloads, never on JSON requests |
| API-49 | SHOULD | met | info.title and business description in openapi-decided.yaml:2 |
| API-50 | SHOULD | met | Identifier is name/version and href; no foreign id names |
| API-51 | SHOULD | met | Relation named: latestVersionHref, contentHref |
| API-54 | SHOULD | n/a | No Id/Code identifier schemas; identity is the name |
| API-55 | SHOULD | n/a | No standardised business identifier name in scope |
| API-58 | SHOULD | met | 6 enum declarations incl. VocabularyStatus |
| API-60 | SHOULD | met | 13 `required: true` entries |
| API-62 | MUST | n/a | No Kafka events; D45 pull only |
| API-79 | SHOULD | n/a | No Kafka topics |
| API-80 | SHOULD | n/a | No Kafka topics |

### ARCH (25 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| ARCH-01 | SHOULD | met | Own store, own roles, no central dependency |
| ARCH-02 | MUST | met | Consumers use only the OpenAPI; no shared classes or DB |
| ARCH-04 | SHOULD | met | Runtime deps are Fuseki and Keycloak only (pom.xml) |
| ARCH-05 | SHOULD | met | API speaks vocabulary, not SPARQL or RDF graphs |
| ARCH-07 | MUST | partly | Backend scales (compose.yaml, no name or host port), but the store and Keycloak are single instances; no HA story |
| ARCH-08 | SHOULD | met | OpenAPI and EUPL 1.2 LICENSE; no proprietary claims |
| ARCH-09 | SHOULD | met | Spring Boot, Jena, Keycloak, nginx, all open source |
| ARCH-11 | SHOULD | met | Search and content operations exist for composition |
| ARCH-13 | SHOULD | met | docs/architecture.md and api-notes.md describe interaction with Schema Manager |
| ARCH-14 | SHOULD | met | Compose CPU/memory variables with D202 defaults |
| ARCH-17 | MUST | partly | Local stack is plain HTTP; encryption at rest is the platform's; recorded deviation DEVIATIONS.md D185 |
| ARCH-18 | MUST | met | Signature checks, SHA-256 content hash, conditional writes, SHACL shapes + test |
| ARCH-19 | MUST | partly | 99.5 percent target stated but not measured (D191, QUALITY.md) |
| ARCH-20 | MUST | met | createdBy marked personal data, never logged (D165); roles least privilege; at rest is platform item |
| ARCH-22 | SHOULD | n/a | No service registry exists in this environment |
| ARCH-23 | SHOULD | met | docs/README.md, api-notes.md and the served OpenAPI |
| ARCH-24 | SHOULD | met | Three Dockerfiles build and deploy independently |
| ARCH-25 | SHOULD | met | One capability: vocabulary management |
| ARCH-26 | SHOULD | met | Backend talks HTTP to Fuseki and Keycloak only |
| ARCH-27 | SHOULD | partly | No events at all; D45 pull-only design is recorded but the rule is not met |
| ARCH-28 | SHOULD | partly | All interactions synchronous; no queue or worker; same D45 design choice |
| ARCH-30 | SHOULD | met | Two realm roles, two store users, admin user for ops (shiro.ini) |
| ARCH-31 | SHOULD | met | nginx limits, ApiFilter checks, role checks, edge/internal network split |
| ARCH-33 | SHOULD | met | Store read retries and conditional write retries (StoreClient.java:66, VocabularyService.java:712) |
| ARCH-34 | SHOULD | met | Two Resilience4j breakers (ResilienceConfig.java:33) |

### CODE (25 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| CODE-06 | MUST | met | Small focused methods; services delegate to store and mapper |
| CODE-09 | MUST | met | Create and version field validators stay separate (VocabularyService.java:603,649) |
| CODE-11 | MUST | partly | No interfaces; recorded deviation D135 in DEVIATIONS.md |
| CODE-14 | MUST | met | All identifiers English |
| CODE-15 | MUST | met | Comments English |
| CODE-16 | MUST | met | Clear structure; OperationTable is data-driven |
| CODE-17 | MUST | met | Descriptive names throughout |
| CODE-20 | MUST | partly | MDC context and store failures logged, but ProblemAdvice logs only the class name for unexpected 500s |
| CODE-21 | SHOULD | not met | Logstash JSON instead of the Log4J wrapper; recorded deviation D105 |
| CODE-24 | MUST | met | info for completion, warn for connection, error for failures (ApiFilter.java:198, ProblemAdvice.java) |
| CODE-25 | SHOULD | met | error level only on unhandled or store 5xx |
| CODE-30 | SHOULD | met | MDC: operationId, vocabularyName, version, userId, correlationId, traceId |
| CODE-32 | SHOULD | met | Subject id only, no email or token (D80, D165) |
| CODE-33 | SHOULD | partly | Own ProblemException base; no shared Simpl framework; D104 records the model but CODE-33 not listed as a deviation |
| CODE-34 | MUST | met | One handler path: ProblemAdvice + ApiErrorController + ApiFilter ProblemWriter |
| CODE-35 | MUST | met | Handlers cover framework (MaxUploadSize), generic Exception, and problem exceptions |
| CODE-36 | MUST | met | Each problem type has fixed type, title, status, detail (ProblemFactory.java) |
| CODE-44 | SHOULD | partly | Problem type URNs act as codes per D104; no code enum as such |
| CODE-45 | SHOULD | met | Host ports only via the nginx proxy; backend not published |
| CODE-46 | SHOULD | met | Breakers around store and key fetch |
| CODE-48 | SHOULD | met | Constructor injection, Spring beans everywhere |
| CODE-50 | SHOULD | not met | No central log shipping; recorded deviation D105 |
| CODE-52 | SHOULD | not met | Not the Simpl log format; recorded deviation D105 |
| CODE-54 | MUST | met | Spotless google-java-format enforced in mvn verify |
| CODE-55 | SHOULD | met | Spotless config, ESLint and Prettier configs present |

### DATA (28 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| DATA-01 | SHOULD | met | CDM delivered as build input (input/cdm) |
| DATA-02 | SHOULD | met | docs/logical-data-model.md traced to the CDM |
| DATA-03 | SHOULD | met | Physical model as four SHACL shapes + ShaclValidationTest |
| DATA-04 | SHOULD | met | LDM describes business entities, not wire or storage only |
| DATA-05 | SHOULD | n/a | CDM is input; LDM adds only technical notes marked as such |
| DATA-06 | SHOULD | n/a | Input CDM; build changes recorded |
| DATA-07 | SHOULD | met | Status values ACTIVE/DEPRECATED listed in glossary state tables |
| DATA-08 | SHOULD | met | Association labelled 'registers' in glossary |
| DATA-09 | SHOULD | met | Business nouns: InternalVocabulary, ExternalVocabulary |
| DATA-10 | SHOULD | partly | LDM uses typed attributes; difference with CDM listed for owners (D117) |
| DATA-11 | SHOULD | n/a | No boolean flags introduced |
| DATA-12 | SHOULD | met | creationDate, lastUpdateDate named after events |
| DATA-13 | SHOULD | n/a | Input CDM |
| DATA-14 | SHOULD | met | Search request classes excluded from the domain model (D117) |
| DATA-15 | SHOULD | met | Technical tokens (lastChangeId) separated and marked |
| DATA-16 | SHOULD | met | No attribute appears twice in the LDM tables |
| DATA-17 | SHOULD | not met | LDM has tables but no diagram; D87 asked for one diagram |
| DATA-19 | SHOULD | met | Types and identities (name, name+version) declared per entity |
| DATA-20 | SHOULD | partly | Relations described in text and tables, no explicit multiplicities |
| DATA-21 | SHOULD | n/a | No many-to-many with data outside the key structure |
| DATA-22 | SHOULD | met | One shape file per graph, the RDF equivalent of a class per table |
| DATA-23 | SHOULD | met | xsd:integer, base64 chunks documented |
| DATA-24 | SHOULD | met | Identity IRIs and name/version keys shown |
| DATA-25 | SHOULD | partly | No index declarations; D188 requires an index on the sort key but none is documented in assembler.ttl |
| DATA-26 | MUST | met | CDM snapshot pinned; differences recorded |
| DATA-27 | MUST | met | Decisions keep the API contract in step (D79 list) |
| DATA-28 | MUST | met | Docs updated through run feedback (D96 to D141) |
| DATA-29 | MUST | met | decisions.md + generated openapi-decided.yaml from one generator |

### DDD (2 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| DDD-03 | MUST | met | docs/glossary.md: term, one-line definition, CDM class per row |
| DDD-14 | MUST | met | Translation in one place (ResponseMapper, Dtos); no foreign context terms in the API |

### MACH (6 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| MACH-01 | SHOULD | met | Per-service Dockerfiles; backend independently scalable |
| MACH-02 | MUST | met | No other component's store or internals touched |
| MACH-03 | MUST | met | All 19 operations in openapi-decided.yaml, served by the service |
| MACH-06 | SHOULD | met | No session or lock state; two instances verified (ApiIntegrationTest concurrency test) |
| MACH-07 | MUST | met | Config and secrets from env; .env generated, mode 600 |
| MACH-09 | SHOULD | met | Containers, --scale backend=2, graceful shutdown (application.yaml, compose stop_grace_period) |

### MSV (5 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| MSV-02 | MUST | met | Fuseki owned by this component; other graphs untouched |
| MSV-04 | MUST | n/a | No events published or consumed (D45) |
| MSV-06 | MUST | met | Timeouts per dependency in application.yaml; 503 body and Retry-After defined |
| MSV-09 | MUST | met | Correlation id read, created, returned, logged, forwarded (ObservabilityFilter.java, OutgoingHeaders.java) |
| MSV-10 | SHOULD | met | Logstash JSON logs, Prometheus metrics per operation at zero on start |

### NFR (6 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| NFR-05 | SHOULD | met | LIMIT on every query; 4 upload slots; compose limits matching D202 |
| NFR-06 | MUST | met | Q3 targets, RTO 30 min, RPO 24 h; backup/restore scripts and tested round trip |
| NFR-08 | SHOULD | met | JSON logs with ids, Prometheus counters/timers/errors, traceparent forwarded |
| NFR-11 | SHOULD | met | Env-only configuration; no host paths inside images |
| NFR-12 | SHOULD | met | Q4 and D99 design load and stated scaling |
| NFR-13 | MUST | met | QUALITY.md table with target, measured value, verdict, and 'not measured' with reason (D191) |

### OPS (6 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OPS-01 | SHOULD | met | Local products; no OVH managed service |
| OPS-02 | SHOULD | met | Synthetic realm users; tests seed their own data |
| OPS-03 | SHOULD | n/a | No production data used |
| OPS-17 | SHOULD | n/a | No git repository or branches in the build |
| OPS-29 | SHOULD | n/a | No Helm chart; compose values are overridable variables |
| OPS-37 | MUST | partly | Spotless, ESLint, Prettier and JaCoCo gates run in mvn verify; but no pipeline exists, deviation D95 |

### OWA (1 rule)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OWA-API8 | SHOULD | partly | Security headers and fixed errors in nginx (nginx.conf); but local transport is HTTP only, recorded deviation D185 |

### OWASP (3 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OWASP-01 | MUST | partly | A02, A05, A08, A10 genuinely met; A04, A07, A09 rest on recorded platform deviations |
| OWASP-05 | MUST | met | THREATS.md, STRIDE per operation group with mitigations |
| OWASP-10 | MUST | partly | Auth failures, role denials and validation failures logged and counted in metrics; alerting is platform (D185) |

### OWT (6 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OWT-A02 | MUST | met | Actuator health/info/prometheus only, on an unpublished management port, /actuator 404 via proxy; fixed problem bodies |
| OWT-A04 | MUST | partly | Standard libraries only, no secrets in code or logs; but plain HTTP locally, recorded deviation D185 |
| OWT-A07 | MUST | partly | Token verified on every call, signature, issuer, audience, expiry, algorithm allow (TokenVerifier.java:46-119); failed-token limiting deferred (D164) |
| OWT-A08 | MUST | met | Turtle validated before storage, SHA-256 identity check, no unsafe deserialisation |
| OWT-A09 | MUST | partly | 401/403/validation events logged without sensitive data; alerting and monitoring are platform |
| OWT-A10 | MUST | met | Default deny (D84), one store update per write, defined 503 outcomes, fail closed on key fetch |

### PRIN (5 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| PRIN-01 | MUST | met | The machinery (ApiFilter, OperationTable, QueryParams) all traces to decided check orders and D206; no spare layers |
| PRIN-02 | MUST | met | TRACEABILITY.md maps every story, criterion and decision to code and tests |
| PRIN-03 | SHOULD | met | No interface without a second use (D135); no speculative generics |
| PRIN-05 | MUST | met | Limits, timeouts, ports all env with documented defaults (AppProperties.java) |
| PRIN-06 | MUST | met | stack.sh creates defaults; the app starts with zero configuration |

### REUSE (8 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| REUSE-01 | MUST | met | Nimbus for JWT and keys, Keycloak for identity, MessageDigest for hashing; no own security code |
| REUSE-02 | SHOULD | met | Jena parses Turtle, Jackson parses JSON, servlet API parses multipart; minus one small own query-string helper |
| REUSE-03 | SHOULD | met | Fuseki, Keycloak, nginx products configured, not built |
| REUSE-04 | MUST | met | HTTP/OpenAPI, OIDC, JSON, RFC 9457 problem details; no own envelope |
| REUSE-05 | SHOULD | met | REUSE.md 'not used' table covers every catalogue item with a reason |
| REUSE-06 | SHOULD | met | Named pattern table, each with a real problem; no pattern without a problem (breaker, optimistic write, single-flight cache) |
| REUSE-07 | MUST | met | REUSE.md per capability, verified true against the code |
| REUSE-09 | SHOULD | met | No vendored sources; Silk jar removal is packaging, not a fork |

### SEC (10 rules)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| SEC-01 | MUST | met | THREATS.md before and during implementation |
| SEC-02 | MUST | met | Parameterised SPARQL, input bounds, fixed problem bodies |
| SEC-07 | SHOULD | met | oidc-client-ts + Keycloak realm; token verified per call |
| SEC-11 | SHOULD | not met | No central log shipping; recorded deviation D105 |
| SEC-12 | SHOULD | not met | No authorisation gateway; backend enforces; not listed as a deviation, only implied by D17 |
| SEC-13 | SHOULD | n/a | No Tier 2 channel in this build |
| SEC-15 | SHOULD | n/a | No agent-to-agent calls |
| SEC-22 | SHOULD | met | Store read/update/admin users are technical accounts |
| SEC-23 | SHOULD | met | Rights via realm roles GA_VOCABULARY_ADMIN/VIEWER |
| SEC-X01 | MUST | not met | Missing store credential does not stop start-up; empty default AppProperties.java:53; not recorded anywhere |

### SIMPL (1 rule)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| SIMPL-S01 | MUST | n/a | No Tier 2 channel exists; the build makes no outgoing participant calls |

### SOA (1 rule)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| SOA-05 | SHOULD | met | /v1/health served with cached keys while Keycloak is down; dependencies' failure declared as 503 in the contract (D44) |

### UX (1 rule)

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| UX-01 | MUST | partly | PrimeVue unstyled and Tailwind instead of the Simpl design system; the guidelines library is unavailable (D167) |

## 3. Disagreements with the build's own documents

The three documents are unusually honest. Disagreements found:

- **SEC-X01**: not mentioned in DEVIATIONS.md, REUSE.md or QUALITY.md. I judge it not met. The rule demands start-up failure on a missing outgoing credential; the build starts with an empty Basic credential and fails per request.
- **ARCH-07**: the build presents D102 (two backend instances) as the scaling story and never states that the store and Keycloak are single points of failure. I judge the MUST only partly met and unowned.
- **DATA-17 and D87**: REUSE/QUALITY do not claim it, but no document flags that the logical model lacks the diagram D87 explicitly requires. I judge not met.
- **CODE-20**: QUALITY.md's log story is better than the code. Unexpected 500s go through ProblemAdvice, which logs `exception.getClass().getSimpleName()` only. A 500 in production cannot be diagnosed from the logs alone.
- **REUSE.md under D93**: it names ApiFilter, QueryParams, DateFilter and friends as the validation choice, but QueryParams is a hand-written parser and encoder for a standard format and has no per-component row with the product it could have reused, which D93 asks for.
- **OPS-37**: DEVIATIONS records it as not met (D95). I judge partly met rather than not met: the enforcement itself (Spotless, ESLint, JaCoCo gate, Trivy) exists and fails the build, only the pipeline wrapping is absent.
- The other way round: the build is harsher than justified in two places. Q1 is reported as only a sample, but the 60 second measurement plus D188's step-70 responsibility satisfies NFR-13, and OWT-A02 is not claimed explicitly anywhere although every part of it is clearly in place.

## 4. Findings for the next run

1. **SEC-X01 needs a check, not prose.** The brief or rules should ask for start-up validation of outgoing credentials (fail fast when `STORE_*_PASSWORD` is missing), and the review step should look for it.
2. **D193 should name Fuseki 6.4.0 or later.** The build had to upgrade from 6.2.0 to clear 30 CRITICALs; the decision still pins the old version.
3. **D176 should be reconciled with D82.** The receipt object was never built and `compact.sh` carries dead cleanup code for it. One decision should say the change token replaces receipts and drop the cleanup.
4. **D87 should name the diagram format** (for example a mermaid block in the markdown) or drop the word diagram; the current text invites a tables-only deliverable and DATA-17 fails silently.
5. **Store HA belongs in the decisions.** Ask for a stated position on Fuseki replication or an explicit accepted risk, otherwise ARCH-07 stays an unowned MUST gap on every run.
6. **SEC-12/13 should be listed as recorded items** whenever the Tier 1 gateway is out of scope, so the deviation list covers the whole SEC prefix.
7. **ProblemAdvice should log the stack** for unexpected exceptions (or reuse ApiFilter's `log.error(msg, e)` path), making CODE-20 fully met.
8. **Per-component D93 rows**: any own class over about 100 lines that does parsing or plumbing (QueryParams is the case) should get a REUSE.md row naming the product it could have reused.
9. **D99 full load**: five hours of API seeding is impractical for a build. Give each build a store seeding script (direct TDB2 load) so the design load is measurable inside the build too.

=== SUMMARY ===

Reviewed 160 review rules at step 70: 114 met, 21 partly, 7 not met, 18 not applicable. MUST rules: 42 met, 12 partly, 1 not met, 3 not applicable.

The build is strong. Reuse is real and honestly recorded, all store queries are bounded, limits, health, shutdown, metrics and correlation ids are genuinely implemented, the threat model exists, and the coverage and scan claims check out against the artefacts.

Two MUSTs fail or lag. SEC-X01 fails: a missing store credential does not stop the backend at start-up, and nothing records it. ARCH-07 is partly met: only the backend scales, the Fuseki store and Keycloak are single instances with no stated risk.

Other gaps: the logical data model has no diagram though D87 and DATA-17 ask for one; SEC-12 is neither implemented nor recorded; unexpected 500s log only the class name, so CODE-20 is only partly met; the UI omits Accept headers on JSON calls.

The build's own documents are accurate, but they under-report SEC-X01, the store single point of failure, and the missing diagram. The listed fixes are small and mostly decisions, not code.