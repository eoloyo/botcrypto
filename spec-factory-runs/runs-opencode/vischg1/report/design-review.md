# Design review

Independent check of the build's self judgement, from the code. All evidence below is from `build/work/` unless noted.

## 1. In short

Rules reviewed: 161 with `check: review` and step 70. Verdicts:
- MUST (59): 40 met, 16 partly, 3 not applicable.
- SHOULD (102): 65 met, 15 partly, 10 not met, 11 not applicable.

By prefix: DDD 2/2 met. MACH 6 met, 1 partly. MSV 4 met, 1 n/a. OWT 4 met, 3 partly. REUSE 3 met, 4 partly. NFR 4 met, 1 partly. PRIN 5 met, SOA 1 not met. API 15 met, 2 partly, 4 n/a. CODE 19 met, 6 partly. ARCH 21 met, 3 partly, 1 not met, 1 n/a. DATA 14 met, 4 partly, 9 not met, 1 n/a. SEC 5 met, 4 partly, 2 n/a. OPS 2 met, 1 partly, 3 n/a. OWASP 2 met, 1 partly. UX 1 met.

**Five most important findings**
1. The model deliverables of D87 are incomplete: the logical model is a table in `docs/architecture.md:55` with no diagram, and the physical model as SHACL shapes was not delivered at all. Nine DATA rules fail on this.
2. SOA-05: the served contract declares 503 only on `/health` (`openapi-decided.yaml:103`). No store-dependent operation says in the contract that it can answer 503.
3. SEC-X01: application.yaml:51-54 bakes fallback store credentials (`read-secret`) into the image. Compose requires them as env so the stack is safe, but the rule demands a missing credential stops the component, with no fallback.
4. REUSE.md is incomplete against D93 and REUSE-07: it never states which request validation approach was chosen, has no rows for own infrastructure components over 100 lines (`ApiSupport` 352, `VocabularyRepository` 1051, `RequestPipelineFilter` 320, `OperationTable` 212), and misses http-client and participant-shared-code rows. It also cites a `stop_grace_period` that compose.yaml does not have.
5. Security events: token failures and 403 denials are answered silently, no log line ever carries them (`RequestPipelineFilter`); alerts can only use `vm_api_errors` counters (`OperationMetrics.java:21`). OWT-A09 and OWASP-10 partly.

## 2. Verdicts

### DDD
| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| DDD-03 | MUST | met | `docs/glossary.md`: term, definition, CDM class per row; all 7 CDM classes appear. |
| DDD-14 | MUST | met | API uses own terms only; the other context appears only as a caller (`docs/glossary.md` Schema Manager row). No EDC or Schema Manager vocabulary in `openapi-decided.yaml`. |

### MACH, MSV
| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| MACH-01 | SHOULD | met | One build command per artifact (`stack.sh`), backend scales by `replicas` (compose.yaml:90), no coupled deployment steps. |
| MACH-02 | MUST | met | UI talks only `/v1` through nginx (ui/src/api/client.ts:1); backend talks only Fuseki HTTP and Keycloak JWKS; no foreign databases or classes. |
| MACH-03 | MUST | met | All 20 operations declared in the served contract; searches are read-only POST queries per contract. |
| MACH-04 | MUST | met | Same public API for UI and tests; no UI-only endpoint exists (`OperationTable.java:22-146`). |
| MACH-06 | SHOULD | met | No per-request server state but UploadSlots (per-instance, named in DEVIATIONS.md) and the realm key cache (public keys, per D44). |
| MACH-07 | MUST | partly | Secrets come from env in the delivered path (stack.sh, compose), but application.yaml:50-54 carries fallback store passwords in the image. |
| MACH-09 | SHOULD | met | Containers everywhere; `server.shutdown: graceful` (application.yaml:3) plus 20 s lifecycle; scale via compose. |
| MSV-02 | MUST | met | Only the backend and its own ops scripts reach Fuseki; store publishes no host port (compose.yaml:51, D83). |
| MSV-04 | MUST | n/a | No events are published or consumed (D45, pull only). |
| MSV-06 | MUST | met | Timeouts 2 s/10 s/45 s, retries 200/400 ms reads only, 503 bodies for store and IdP (FusekiClient.java:29-32, Problems.java storeUnavailable). |
| MSV-09 | MUST | met | `TraceContextFilter.java:47-51` creates/returns X-Correlation-Id; FusekiClient.java:140-147 forwards it; logstash MDC in every line. |
| MSV-10 | SHOULD | met | JSON logs (logback-spring.xml), Prometheus per operation with counters pre-registered at 0 (OperationMetrics.java:28-46). |

### OWT, OWA
| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OWT-A02 | MUST | met | No debug or actuator surface on the API port (management on 8081, never published, compose.yaml:6); same origin, no CORS; error bodies carry no internals (ProblemErrorReportValve, `setShowReport(false)`). |
| OWT-A04 | MUST | partly | Standard crypto only (Nimbus, JDK); secrets never logged; TLS and encryption at rest deferred to the platform (D185, recorded). |
| OWT-A07 | MUST | partly | Token fully validated every call (TokenService.java:41-93, issuer, audience, expiry, skew 0); no credentials in URLs; failed-token limiting deferred (D164, recorded). |
| OWT-A08 | MUST | met | External content parsed as data with Jena, never deserialised into objects; every image pinned by digest (compose.yaml:10, Dockerfiles). |
| OWT-A09 | MUST | partly | Denials, 401 and 403 are not logged; they surface only as error counters. Alerting deferred (D185). |
| OWT-A10 | MUST | met | Every rejection has a decided problem body; unknown key id fails closed (RealmKeyProvider.java:69-109); one store transaction per write (D8). |
| OWA-API8 | SHOULD | partly | Contract states an https server and clean errors; local transport is plain HTTP and no CORS decision in the contract itself (D126, D185). |

### REUSE, NFR
| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| REUSE-01 | MUST | met | Nimbus for JWT and JWKS, keycloak-js for login, JDK SHA-256; no own crypto, token handling or login code. |
| REUSE-02 | SHOULD | partly | Jena RIOT parses Turtle, Jena builds SPARQL, but N-Triples rendering (TurtleDocument.java:184-211), prefix directive scanning (line 29), media type and traceparent parsing are hand written. |
| REUSE-03 | SHOULD | met | Fuseki, Keycloak, nginx, Tomcat, resilience4j, JDK HttpClient; nothing of that kind built inside the component. |
| REUSE-04 | MUST | met | HTTP with OpenAPI, OIDC, JSON, RFC 9457 problem+json; no own protocol or envelope (D48 recorded for URN prefixes). |
| REUSE-05 | SHOULD | partly | E6 records the catalogue check, but the D93 verdict (validator vs own code plus comparison test, said in REUSE.md) is missing, and no own test compares the validation code to openapi-decided.yaml. |
| REUSE-06 | SHOULD | met | Nine named patterns with locations (REUSE.md:31-43); no pattern applied where no problem exists; the own router exists because D84 and D206 decide it. |
| REUSE-07 | MUST | partly | REUSE.md exists and covers much, but is incomplete (finding 4) and contains one false detail: "compose stop_grace_period" is not in compose.yaml. |
| REUSE-09 | SHOULD | met | No vendored or patched library code; the store image deletes one unused third-party jar, recorded and evidenced (fuseki/Dockerfile, DEVIATIONS.md). |
| NFR-05 | SHOULD | met | Every query carries LIMIT (VocabularyRepository), slots bounded at 4 (UploadSlots.java:15), bounded head and body checks, CPU and memory limits on every container (compose.yaml:33-36, 91-94, 172-176, 199-203). |
| NFR-06 | MUST | partly | Targets RTO 30 min and RPO 24 h are stated; backup, restore with count check, compaction delivered and tested (scripts/restore-inner.sh); the D191 sentence "Availability: not measured; needs production monitoring" is missing (QUALITY.md:57-81). |
| NFR-08 | SHOULD | met | Structured logs with correlation id, per operation rate, error and duration metrics, traceparent forwarded to both dependencies (FusekiClient.java:140-147). |
| NFR-11 | SHOULD | met | Config only through env or generated files; no host paths baked into images. |
| NFR-12 | SHOULD | met | Design load and scaling stated with the stateful part named (QUALITY.md Q4, D189). |
| NFR-13 | MUST | partly | Q1 to Q6 carry measurements, but the availability target is neither measured nor listed as not measured with the reason (D191). |

### PRIN, SOA
| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| PRIN-01 | MUST | met | Simplest viable design; everything built traces to a decision or rule (TRACEABILITY.md), including the operation table (D206). |
| PRIN-02 | MUST | met | TRACEABILITY.md maps all 40 stories, all 228 decisions, with code and tests. |
| PRIN-03 | SHOULD | met | Helpers (ApiSupport, Names, Problems) have many real users; D135 forbids interfaces for single implementations. |
| PRIN-05 | MUST | met | Ports, URLs, audience, content base, store URL all from env with defaults (application.yaml:44-54); decided limits are constants by decision. |
| PRIN-06 | MUST | met | stack.sh creates .env, every app setting has a working default; the stack starts without user configuration. |
| SOA-05 | SHOULD | not met | The contract that the build serves declares 503 only on `/health` (openapi-decided.yaml:103); the store-dependent operations that can answer 503 do not say so. |

### API
| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| API-01 | MUST | met | The CDM is in the build input and `docs/glossary.md` maps every exposed schema to a CDM class. |
| API-02 | SHOULD | partly | `openapi-decided.yaml` defines schemas locally; it carries no references to CDM types; the correspondence lives only in docs (architecture.md:55-70). |
| API-03 | SHOULD | met | The served document is the published input file with the decided changes applied by hand (D87); nothing in the code generates it. |
| API-10 | SHOULD | met | `/vocabularies`, `/external-vocabularies`; the singular `/external-vocabulary/searches` is inherited unchanged from the published contract. |
| API-11 | SHOULD | met | GET reads, POST creates and queries, PATCH status, DELETE external only. |
| API-15 | SHOULD | met | American spellings throughout (`aliasUris`, `lastUpdateDate`). |
| API-19 | SHOULD | met | `contentHref`, `latestVersionHref`, `validationWarnings` carry business meaning. |
| API-22 | SHOULD | met | Realistic examples (`HealthcareVocabulary`, Dublin Core, real Turtle), no `string` placeholders. |
| API-28 | SHOULD | met | Documents, collections and the search controller resources; all declared paths. |
| API-30 | SHOULD | met | `/vocabularies/{vocabularyName}`, `/versions/{version}` shapes. |
| API-35 | SHOULD | met | UI client sends Accept on every request (client.ts `requestHeaders`); the backend sends Accept on the JWKS call (RealmKeyProvider.java:140). |
| API-49 | SHOULD | met | info.description opens with the business purpose, then the decided changes (openapi-decided.yaml:3-34). |
| API-50 | SHOULD | partly | The identity property is `name` (and version number), no `id` or `code`; kept as the published contract decides (D97). |
| API-51 | SHOULD | met | Relations are named after the relation (`latestVersion`, `vocabulary`). |
| API-54 | SHOULD | n/a | No identifier-typed schemas exist (name and int version only). |
| API-55 | SHOULD | n/a | No standardised business identifier exists for this domain. |
| API-58 | SHOULD | met | `VocabularyStatus` enum and sort enums declared (openapi-decided.yaml:1132-1160). |
| API-60 | SHOULD | met | Path and body required flags present (12 occurrences of `required: true` on parameters). |
| API-62 | MUST | n/a | No Kafka, no events (D45). |
| API-79 | SHOULD | n/a | No Kafka topics. |
| API-80 | SHOULD | n/a | No Kafka topics. |

### CODE
| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| CODE-06 | MUST | met | Methods are single purpose across the codebase (checked VocabularyService, controllers, filter). |
| CODE-09 | MUST | met | Similar looking paths stay separate (create vs new version, name vs namespace conflict reporting). |
| CODE-11 | MUST | partly | Concrete dependencies everywhere, one implementation each; recorded deviation (D135). |
| CODE-14 | MUST | met | English identifiers only. |
| CODE-15 | MUST | met | English comments only. |
| CODE-16 | MUST | met | Readable, well named, no clever code. |
| CODE-17 | MUST | met | Names describe role and meaning. |
| CODE-20 | MUST | partly | Denials and rejected inputs produce no log line; only store errors, unhandled errors and key fetches are logged. Metrics help, logs alone do not. |
| CODE-21 | SHOULD | partly | JSON logstash lines; Simpl LogWrapper out of scope (D105, recorded). |
| CODE-24 | MUST | met | Levels match severity (info for key load, warn for retryable failure, error for real failure). |
| CODE-25 | SHOULD | met | Error used only in GlobalExceptionHandler and the filter catch all. |
| CODE-30 | SHOULD | met | MDC fields on every line (TraceContextFilter, controllers). |
| CODE-32 | SHOULD | met | Only the token subject appears; never email or token content. |
| CODE-33 | SHOULD | met | One base exception (ProblemException) per D104. |
| CODE-34 | MUST | met | One handler for every exception path, plus the valve for the pre-routing layer. |
| CODE-35 | MUST | met | The handler covers app, servlet and store errors; the valve covers the server layer. |
| CODE-36 | MUST | met | Every problem body defined in Problems.java. |
| CODE-44 | SHOULD | met | Problem types are the error codes (D104). |
| CODE-45 | SHOULD | partly | The nginx proxy authenticates nothing; token checks are in the service; production gateway deferred (D17, E6). |
| CODE-46 | SHOULD | met | resilience4j around store calls and key fetch (ResilienceConfig.java). |
| CODE-48 | SHOULD | met | Constructor injection throughout, no new inside handlers. |
| CODE-50 | SHOULD | partly | Logs to stdout; no shipping (D105, recorded). |
| CODE-52 | SHOULD | partly | JSON lines per D96, not the Simpl format (D105, recorded). |
| CODE-54 | MUST | met | Formatter, linter, exception model, naming all applied and checked. |
| CODE-55 | SHOULD | met | Spotless with a fixed style (pom.xml:173-191); ESLint plus Prettier fail the UI build (package.json). |

### ARCH (project)
| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| ARCH-01 | SHOULD | met | Self contained component with published search and content APIs for other participants. |
| ARCH-02 | MUST | met | Consumers talk only to the contract; the build even documents the contract drift. |
| ARCH-04 | SHOULD | met | Two runtime dependencies: Fuseki and Keycloak. |
| ARCH-05 | SHOULD | met | Business oriented API, store model hidden behind the service. |
| ARCH-07 | MUST | partly | Backend scales to two, but Fuseki runs as one node with no replica; only backups answer its failure. |
| ARCH-08 | SHOULD | met | Open spec, EUPL licence, open-source components only. |
| ARCH-09 | SHOULD | met | No proprietary or vendor technology. |
| ARCH-11 | SHOULD | met | Composable by design: searches and downloads for Schema Manager. |
| ARCH-13 | SHOULD | met | docs/architecture.md and api-notes describe interop without assuming an implementation. |
| ARCH-14 | SHOULD | met | CPU and memory limits are overridable variables (D98, compose.yaml). |
| ARCH-17 | MUST | partly | Access control and internal networks yes; no TLS in transit and no encryption at rest (D185, recorded). |
| ARCH-18 | MUST | met | Integrity through one conditional store transaction per write and receipts. |
| ARCH-19 | MUST | partly | Backups and restore exist; a single store node and the 24 h recovery point are a bound, not a guarantee. |
| ARCH-20 | MUST | met | No emails or names in logs (D80, D173); createdBy as personal data marked and accepted (D165). |
| ARCH-22 | SHOULD | n/a | No service registry exists in a factory build. |
| ARCH-23 | SHOULD | met | Business purpose and interface documented. |
| ARCH-24 | SHOULD | met | Built and deployed standalone. |
| ARCH-25 | SHOULD | met | One capability: vocabulary lifecycle and content. |
| ARCH-26 | SHOULD | met | APIs only between components; shared store is own data. |
| ARCH-27 | SHOULD | not met | The component publishes no events and reacts to none (D45 pull only, decided; REUSE.md:29 records the choice). |
| ARCH-28 | SHOULD | n/a | No async work exists; uploads are intentionally blocked calls with slots (D92). |
| ARCH-30 | SHOULD | met | Default deny with one rule per operation (D84, RequestPipelineFilter); least privilege store users (`vm-read`, `vm-update`). |
| ARCH-31 | SHOULD | met | Three layers: proxy limits, service checks, store authentication (D83). |
| ARCH-33 | SHOULD | met | Store reads retried with backoff (FusekiClient.java:59-74). |
| ARCH-34 | SHOULD | met | Circuit breakers on both dependencies (ResilienceConfig.java:27-40). |

### DATA
Judged against the CDM as shipped and the model documents the build delivers.
| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| DATA-01 | SHOULD | met | CDM delivered as input (`input/cdm/vocabulary-manager-be.md`), used by the glossary and LDM. |
| DATA-02 | SHOULD | partly | LDM as a table in architecture.md:55-70; D87 also asks for one diagram, which is missing. |
| DATA-03 | SHOULD | not met | No physical model delivered; D87 wants SHACL shapes of each named graph, run against stored data. |
| DATA-04 | SHOULD | met | The CDM speaks business only. |
| DATA-05 | SHOULD | met | No UUIDs, keys, audit or security fields in the CDM. |
| DATA-06 | SHOULD | met | Relations are associations in the CDM diagram. |
| DATA-07 | SHOULD | met | Status values and warning codes listed as value sets (CDM lines 131-136). |
| DATA-08 | SHOULD | met | Verbs on every association (creates and manages, has versions, deprecates). |
| DATA-09 | SHOULD | met | Mermaid classes with noun names. |
| DATA-10 | SHOULD | not met | CDM attributes carry no types at all; D117 and D207 record it as an owner point, the LDM has none either. |
| DATA-11 | SHOULD | met | No boolean flags. |
| DATA-12 | SHOULD | met | `creationDate`, `lastUpdateDate`. |
| DATA-13 | SHOULD | met | Multiplicities at both ends (CDM lines 116-128). |
| DATA-14 | SHOULD | not met | `VocabularySearch` and `ExternalVocabularySearch` are request classes held as owned entities; recorded as a CDM owner point (D207). |
| DATA-15 | SHOULD | met | No technical business mix in the CDM. |
| DATA-16 | SHOULD | partly | `description` sits on the vocabulary and on the version; the build removes it from the vocabulary and documents the difference. |
| DATA-17 | SHOULD | not met | No UML class diagram; only tables. |
| DATA-19 | SHOULD | not met | LDM has no attribute types and declares no candidate keys. |
| DATA-20 | SHOULD | partly | Relations listed without multiplicities. |
| DATA-21 | SHOULD | n/a | No many-to-many with own data. |
| DATA-22 | SHOULD | not met | No PDM delivered (store table in architecture.md is prose, not a model). |
| DATA-23 | SHOULD | not met | No PDM columns with physical types. |
| DATA-24 | SHOULD | not met | No PDM showing keys. |
| DATA-25 | SHOULD | not met | No PDM with access structures. |
| DATA-26 | MUST | partly | API, glossary and docs updated for D211 to D214, but the CDM itself cannot be updated in this build; differences are recorded as owner questions. |
| DATA-27 | MUST | met | openapi-decided.yaml carries D211 to D214 (info.description lines 30-34). |
| DATA-28 | MUST | met | Glossary state tables updated for D212 and D214. |
| DATA-29 | MUST | met | One source: the served openapi-decided.yaml drives validation, fuzzing and the operation table. |

### SEC, OPS, OWASP, UX, SIMPL
| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| SEC-01 | MUST | met | THREATS.md: STRIDE per operation group, written before the code. |
| SEC-02 | MUST | met | Practices above followed; lint, format, tests gate the build. |
| SEC-07 | SHOULD | met | Keycloak OIDC realm with audience mapper (realm-simpl.json). |
| SEC-11 | SHOULD | partly | stdout JSON only, no ELK (D105, recorded). |
| SEC-12 | SHOULD | partly | No gateway in the factory stack; the service applies the rules itself (D17). |
| SEC-13 | SHOULD | partly | Same as SEC-12; no Tier 2 channel exists. |
| SEC-15 | SHOULD | n/a | No agent-to-agent calls. |
| SEC-22 | SHOULD | met | `vm-admin` technical account only for operations scripts (scripts/store-lib.sh). |
| SEC-23 | SHOULD | met | Rights via two realm roles on users, never directly. |
| OPS-01 | SHOULD | met | No OVH managed services, everything self hosted. |
| OPS-02 | SHOULD | met | Synthetic users and generated vocabularies only (E1, unique run ids). |
| OPS-03 | SHOULD | n/a | No production data. |
| OPS-17 | SHOULD | n/a | No repository branching exists in a factory build. |
| OPS-29 | SHOULD | n/a | No Helm chart delivered. |
| OPS-37 | MUST | partly | No pipeline by design (D95); the gates run in the build itself, not from the first pipeline version (none exists). |
| OWASP-01 | MUST | met | Injection, size and token handling covered as reviewed under OWT. |
| OWASP-05 | MUST | met | THREATS.md shipped and referenced in architecture.md. |
| OWASP-10 | MUST | partly | Same evidence as OWT-A09: monitorable counters, no audit log lines. |
| UX-01 | MUST | met | The decided UI stack plus keyboard model and 0 axe violations (QUALITY.md Q6). |
| SEC-X01 | MUST | partly | Per-channel credentials exist (store read/update apart from the inbound audience), but a missing credential does not stop the bare image: baked defaults in application.yaml answer instead; compose start does fail without them. |
| SIMPL-S01 | MUST | n/a | No Tier 2 participant channel and no stand-in key. |

## 3. Disagreements with the build's own documents

Where the build claims more than the code shows:
- REUSE.md:42 claims graceful shutdown "compose stop_grace_period"; compose.yaml has no such key. One false sentence in the reuse record.
- REUSE.md presents itself as the complete reuse record (REUSE-07). It omits the D93 verdict, rows for the large own infrastructure components, and the http-client row even though the JWKS fetch is an outgoing call the catalogue's simpl-http-client would cover in production.
- QUALITY.md (NFR-06) omits the D191 sentence "Availability: not measured; needs production monitoring", so NFR-13 and NFR-06 are weaker than reported.
- QUALITY.md Q1 reports the throughput measured over 3 minutes; D99 decides 5 minutes. That difference is recorded nowhere.
- DEVIATIONS.md bundles the D185 MUST rules in one row instead of naming each rule (OWT-A04, API-25, ARCH-17, OWT-A09), as D185 requires.

Rules the build does not report at all, which I find below the bar:
- SEC-X01 (baked-in credential fallback) appears in no document.
- SOA-05 (503 missing from the served contract for store-dependent operations) appears in no document.
- MACH-07 as partly, for the same baked-in defaults.
The opposite direction: DEVIATIONS.md records D166 (allowTrace) and the 8192 thresholds honestly; I agree those are met-in-intent deviations, not gaps.

## 4. Findings for the next run

Briefs and decisions:
- D87 should be split: either drop the SHACL PDM and the LDM diagram from the deliverables, or give the writer a template. Nine DATA rules currently hinge on a sentence.
- D93 should have one word for the choice ("own code compared against openapi-decided.yaml by test X"), so REUSE.md can say it. No such comparison test exists today.
- D99 fixes the load test at 5 minutes; QUALITY.md should carry the decided duration, and NFR verification should not accept a shorter one.
- SEC-X01 conflicts with PRIN-06 defaults. The rules should say whether a missing credential stops the image or only the deployed stack.
- D45 and ARCH-27 conflict. The rules should state that pull-only components are allowed to skip events, so the next run does not need to decide again.
- D185 asks each MUST rule to be named in DEVIATIONS.md; say "one row per rule id" in the brief.

Rules:
- SOA-05 cannot be met from the published contract alone; the writer may add 503 responses to openapi-decided.yaml under D79, and should.
- OWT-A09 and OWASP-10 need one line in the brief: which security events must be logged even when alerting is the platform's role (401, 403, admin changes are three cheap ones).
- CODE-20 would be met by the same log lines; one decision covers three rules.

Build discipline:
- Keep the code quality as it is. The pipeline design (conditional writes, receipts, bounded queries) is the strongest part of this build and worth carrying forward unchanged.
