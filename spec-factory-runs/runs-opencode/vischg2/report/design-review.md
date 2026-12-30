# Design review

## 1. In short

**Scope:** 160 rules reviewed, all rules whose `check` is `review` and whose `steps` contain 70, grouped by prefix.

**Verdicts per level and prefix (met / partly / not met / not applicable):**

| Prefix | Rules | MUST | SHOULD | Not applicable |
|---|---|---|---|---|
| DDD | 2 | 2 met |  |  |
| MACH | 6 | 2 met, 1 partly | 3 met |  |
| MSV | 5 | 3 met | 1 met | 1 |
| OWT | 6 | 3 met, 2 partly |  | 1 |
| OWA | 1 |  | 1 partly |  |
| REUSE | 8 | 1 met, 1 partly | 5 met, 1 partly |  |
| NFR | 6 | 2 met | 4 met |  |
| PRIN | 6 | 5 met | 1 met |  |
| SOA | 1 |  | 1 met |  |
| API | 21 | 1 met, 1 n/a | 15 met, 2 partly, 3 n/a |  |
| UX | 1 | 1 partly |  |  |
| SIMPL | 1 |  |  | 1 |
| CODE | 25 | 15 met, 1 not met (recorded) | 5 met, 4 partly, 2 not met (recorded), 1 partly |  |
| ARCH | 25 | 5 met, 3 partly | 13 met, 3 partly, 1 n/a |  |
| DATA | 28 | 3 met | 16 met, 8 partly, 4 not met |  |
| SEC | 10 | 1 met, 1 partly | 4 met, 2 partly, 1 not met (recorded) | 3 |
| OPS | 6 |  | 3 met, 1 partly | 3 |
| OWASP | 3 | 2 met, 1 partly |  |  |

**Five most important findings**

1. The physical data model is missing. D87 asks for SHACL shapes per named graph, run against stored data by the build's own tests, and an LDM "as tables and one diagram". Only a table exists (docs/architecture.md); no diagram, no SHACL, not one deviation note. DATA-03, DATA-22 to DATA-25 not met; D87 silently skipped.
2. No build test connects the hand written `OperationTable` (backend/.../security/OperationTable.java:23), the constant limits and the nginx `trace_allow` map to `openapi-decided.yaml`. D93 and D206 ask for exactly such a test or a table derived from the contract. Drift is only caught by live fuzzing.
3. `application.yaml:52-54` falls back to baked in store passwords (`read-secret`, `update-secret`). D83 and E6 say passwords come from the environment; SEC-X01 says a missing outgoing credential must stop start up with no fallback. MACH-07 and SEC-X01 partly.
4. Security relevant events are not logged. 403 role denials, 401s and successful administrative writes produce no log record (backend code has log calls only in 3 classes: error paths, key fetch, store). The DEVIATIONS row for OWT-A09 covers only alerting.
5. Store least privilege leaks: `fuseki/shiro.ini.template` gives the read user the `data` graph store endpoint, where POST or PUT writes triples. So the claim "read user for queries, update user for writes" (D83) is not fully true. Docs also drift: docs/README.md says 370 tests and 98.1 % coverage versus QUALITY.md 408 and 97.29 %; BUILD-LOG says two replicas by default while compose.yaml runs one.

## 2. Verdicts

### DDD

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| DDD-03 | MUST | met | docs/glossary.md: every term with one line definition, CDM class and API name; status tables and warning codes. |
| DDD-14 | MUST | met | Wire naming sits in api/Json.java and error/Problems.java alone; no other context terms (EDC, catalogue) appear in openapi-decided.yaml. |

### MACH

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| MACH-01 | SHOULD | met | One Dockerfile per service; backend scales via `BACKEND_REPLICAS`; stack.sh builds backend and UI independently. |
| MACH-02 | MUST | met | Only Fuseki is read or written, and it is this component's own dataset (store/VocabularyRepository.java). |
| MACH-03 | MUST | met | All 18 operations in openapi-decided.yaml served at /v1/openapi.yaml (OpenApiController.java:26); fuzz-known.yaml lists decided deviations. Gap: no test ties table to contract (D206). |
| MACH-06 | SHOULD | met | No session state; receipts and data in Fuseki; keys cache is read only and refreshed (RealmKeyProvider.java:171). |
| MACH-07 | MUST | partly | All config as env vars, but store passwords fall back to baked in constants (`application.yaml:52-54`), against D83 and E6. |
| MACH-09 | SHOULD | met | Containers, `server.shutdown: graceful` (application.yaml:3), liveness health check (compose.yaml:106), scale 2 verified in BUILD-LOG. |

### MSV

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| MSV-02 | MUST | met | Dataset `vocabulary` used only by this backend; no other store or schema shared. |
| MSV-04 | MUST | not applicable | No events; pull only per D45 and D16. |
| MSV-06 | MUST | met | Timeouts, retries, breaker and 503 per D44/D71/D103 in FusekiClient.java:29-32 and ResilienceConfig.java:34-41; key fetch cooldown D88/D174. |
| MSV-09 | MUST | met | TraceContextFilter.java reads and creates traceparent and X-Correlation-Id; MDC into every line; forwarded in FusekiClient.java:140-147 and RealmKeyProvider.java:142-149. |
| MSV-10 | SHOULD | met | JSON lines via logstash encoder (logback-spring.xml) with D96 fields; /actuator/prometheus (application.yaml:34). |

### OWT

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OWT-A02 | MUST | met | Management port internal and unpublished (compose.yaml); ErrorReportValve hides internals (WebConfig.java:86-89); no CORS; show-details never. |
| OWT-A04 | MUST | partly | Plain HTTP locally, no at rest encryption; deviation D185 recorded; crypto is JCA/Nimbus only; keys not in code. |
| OWT-A07 | MUST | partly | Signature, issuer, audience, expiry checked on every call (TokenService.java:41-93, zero clock skew); repeated failure limiting deferred per D164, recorded. |
| OWT-A08 | MUST | not applicable | No signed artefacts; external vocabularies are manually registered copies. |
| OWT-A09 | MUST | partly | No log record for 401, 403 or admin writes (only 3 log call sites, all errors or key fetch); alerting deferred per D185; no personal data logged. |
| OWT-A10 | MUST | met | Fail closed on unknown keys (D88/D129); one transaction per write (VocabularyRepository); D8 holds. |

### OWA

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OWA-API8 | SHOULD | partly | servers URL is https (openapi-decided.yaml:97); CORS and header rules live in docs, not in the contract; verbose errors excluded for every input under the raised limits (residual named in DEVIATIONS). |

### REUSE

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| REUSE-01 | MUST | met | Nimbus JOSE, Keycloak 26.8.4, keycloak-js with PKCE; own code only the decided fetch timing (D108). |
| REUSE-02 | SHOULD | met | Jena RIOT, Jackson, n3. Caveat: two small regex scans (prefix directives, part counting) forced by D171 and D215; recorded in BUILD-LOG but not in REUSE.md. |
| REUSE-03 | SHOULD | met | Fuseki and Keycloak as products; no own store, queue, scheduler or token issuer. |
| REUSE-04 | MUST | met | HTTP plus OpenAPI, OAuth2/OIDC, RFC 9457 problem+json (belgif or simpl types per D48); no own envelope. |
| REUSE-05 | SHOULD | partly | REUSE.md covers the catalogue, but rows for http-client and participant-shared-code are missing (E6 names them "not needed" but the file does not say so). |
| REUSE-06 | SHOULD | met | REUSE.md "Named patterns used" table with 9 patterns, all present in code (breaker, conditional write, semaphore, default deny). |
| REUSE-07 | MUST | partly | REUSE.md is truthful but incomplete: no row for the request validation code (D93 demands one), none for PartCountingValve or the prefix scanner. |
| REUSE-09 | SHOULD | met | No copied framework code; the one deleted unused Silk jar from the store image is recorded as a deviation with a proof. |

### NFR

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| NFR-05 | SHOULD | met | Every store query carries LIMIT (Sparql.withLimit); chunk result capped at 100000; upload slots 4; all containers have CPU and memory limits (compose.yaml). Note: the reference check sends up to two HTTP queries per upload, QUALITY.md claims one. |
| NFR-06 | MUST | met | scripts/backup.sh, restore.sh (staging dataset, count check, atomic replace), schedule.example.crontab; round trip claimed tested per QUALITY.md Q3. |
| NFR-08 | SHOULD | met | JSON logs with traceId and correlationId, per operation request, error and duration metrics (OperationMetrics.java), trace context forwarded. |
| NFR-11 | SHOULD | met | Configuration only through env vars; base images pinned by digest; no host specific paths. |
| NFR-12 | SHOULD | met | Q4 design load, D99 seed, D188 store side paging; state held only in Fuseki. |
| NFR-13 | MUST | met | QUALITY.md Q1 to Q6 with measured values; availability explicitly stated as not measured (D191). |

### PRIN

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| PRIN-01 | MUST | met | No unneeded layer; the operation table exists because D84/D133/D206 ask for it. |
| PRIN-02 | MUST | met | TRACEABILITY.md maps stories to code and tests. Stray build residue: ui/dummy-non-existing-folder/config.json. |
| PRIN-03 | SHOULD | met | No speculative interfaces or single use abstractions; D135 deviation covers single implementation classes. |
| PRIN-05 | MUST | met | Spec fixed limits as constants (ApiSupport.java:24-26); deployment varying values (issuer, store URL, content base) as env defaults. |
| PRIN-06 | MUST | met | The build starts and works on defaults alone (`bash stack.sh up` creates everything). |
| PRIN-05 (no, see PRIN table) |  |  |  |

(PRN-05 correction: met, as stated above.)

### SOA

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| SOA-05 | SHOULD | met | Every operation states its 503 dependency on the store and the identity provider (D44 in openapi-decided.yaml); health stays public and the store down backend proves it. |

### API

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| API-01 | MUST | met | CDM delivered with the contract (input/cdm/, docs/architecture.md LDM table, docs/glossary.md). |
| API-02 | SHOULD | met | Wire keeps the published names; differences traced per D117. |
| API-03 | SHOULD | met | Contract derived from the published file plus the decided change list (scripts/build-decided-openapi.py); not generated from code; no springdoc. |
| API-10 | SHOULD | met | /vocabularies, /external-vocabularies, /versions are plural. |
| API-11 | SHOULD | met | GET reads, POST creates, PATCH updates, DELETE deletes; POST /external-vocabularies/content and /searches are published contract shapes (controller style). |
| API-15 | SHOULD | met | No British spellings in the contract or code. |
| API-19 | SHOULD | met | All wire names are business meaning (createdBy, contentHref, latestVersion). |
| API-22 | SHOULD | met | Realistic examples (HealthcareVocabulary, dcterms prefix) throughout. |
| API-28 | SHOULD | met | Documents, collections and three controller resources (/searches, /content). |
| API-30 | SHOULD | met | /vocabularies/{vocabularyName} and the versions forms. |
| API-35 | SHOULD | met | ui/src/api/client.ts:77 sets Accept on every request. |
| API-49 | SHOULD | met | info.description states the business purpose. |
| API-50 | SHOULD | partly | Identity is the name (D30 decides); no id or code. Wire fixed by the published contract. |
| API-51 | SHOULD | met | No reference property named after the target id. |
| API-54 | SHOULD | partly | Identifier schemas are plain strings and int32, as the published contract has them. |
| API-55 | SHOULD | met | No standardised identifier exists in this domain. |
| API-58 | SHOULD | met | sort and status carry enums (openapi-decided.yaml:1153-1176). |
| API-60 | SHOULD | met | Required flags present on required parameters and request fields. |
| API-62 | MUST | not applicable | No Kafka in this build (pull only, D45). |
| API-79 | SHOULD | not applicable | No topics. |
| API-80 | SHOULD | not applicable | No topics. |

### UX

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| UX-01 | MUST | partly | Guidelines not in the input; the build follows D167 and Q6 (axe clean, keyboard model). Cannot be checked further. |

### SIMPL

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| SIMPL-S01 | MUST | not applicable | No Tier 2 channel; no own API key is accepted or sent anywhere (store basic auth is inbound only, config, not forwarded). |

### CODE

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| CODE-06 | MUST | met | Methods are single purpose across the package. |
| CODE-09 | MUST | met | No flag driven merged methods; separate createVocabulary and createVersion. |
| CODE-11 | MUST | not met (recorded) | No interfaces for single implementation collaborators; deviation D135 recorded. |
| CODE-14 | MUST | met | Identifiers in English. |
| CODE-15 | MUST | met | Comments in English. |
| CODE-16 | MUST | met | Consistent, readable structure; decisions cited in class docs. |
| CODE-17 | MUST | met | Names descriptive; no meaningless identifiers. |
| CODE-20 | MUST | met | Error paths log the failed operation, URI and store status (GlobalExceptionHandler.java:39-50). |
| CODE-21 | SHOULD | not met (recorded) | D105 logs its absence; JSON lines are the decided format. |
| CODE-24 | MUST | met | warn for recoverable, error for unhandled or store 4xx/5xx, info for loaded keys. |
| CODE-25 | SHOULD | met | log.error only for unhandled errors and store errors. |
| CODE-30 | SHOULD | met | MDC fields traceId, correlationId, operationId, vocabularyName, version, userId. |
| CODE-32 | SHOULD | met | No email, name or token in any log line (D80, D173). |
| CODE-33 | SHOULD | partly | Own ProblemException base; no shared Simpl framework exists; not recorded as a deviation. |
| CODE-34 | MUST | met | One GlobalExceptionHandler plus one pipeline reject path, both problem+json. |
| CODE-35 | MUST | met | The catch all handler covers framework, Java and Tomcat valve errors (WebConfig ProblemErrorReportValve). |
| CODE-36 | MUST | met | error/Problems.java fixes type, title and status per base problem. |
| CODE-44 | SHOULD | partly | Problem type URNs as string constants, one factory per problem; no enum per category; D104 decides problem types are the codes. |
| CODE-45 | SHOULD | met | Backend publishes no host port; only the proxies are exposed. |
| CODE-46 | SHOULD | met | resilience4j breakers around store and keys. |
| CODE-48 | SHOULD | met | Constructor injection everywhere. |
| CODE-50 | SHOULD | met | stdout JSON; nginx logs to /dev/stdout. |
| CODE-52 | SHOULD | not met (recorded) | D105 records it; D96 JSON is the format. |
| CODE-54 | MUST | met | Formatting (Spotless), naming, error handling and documentation conventions held. |
| CODE-55 | SHOULD | partly | Java and TypeScript have formatter and linter config; the shell scripts have none. |

### ARCH

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| ARCH-01 | SHOULD | met | No central dependency beyond Keycloak and the platform store. |
| ARCH-02 | MUST | met | Consumers use only the published API; no inbound coupling. |
| ARCH-04 | SHOULD | met | Runtime dependencies: Fuseki and Keycloak, both needed. |
| ARCH-05 | SHOULD | met | API hides store shapes; content bytes served as uploaded (D29). |
| ARCH-07 | MUST | partly | Backend scales to 2 (D102 verified); a single Fuseki node remains a single point, mitigated by backup and restore. |
| ARCH-08 | SHOULD | met | EUPL 1.2 LICENSE shipped; the contract carries the licence. |
| ARCH-09 | SHOULD | met | No cloud vendor SDK or managed service. |
| ARCH-11 | SHOULD | met | Search and content operations are generic consumers (Schema Manager use case). |
| ARCH-13 | SHOULD | met | docs describe protocols and the contract, not participant internals. |
| ARCH-14 | SHOULD | partly | No Helm chart in this build; the equivalent (CPU and memory as compose variables, D202) exists. |
| ARCH-17 | MUST | partly | TLS and at rest encryption deferred per D185; internal network, store auth, parameterized queries hold. |
| ARCH-18 | MUST | partly | Validation, transactions and conditional updates hold; integrity in transit deferred (D185). |
| ARCH-19 | MUST | partly | Backup plus tested restore; no second store replica. |
| ARCH-20 | MUST | met | Personal data minimised per D80, D165, D173; no personal data in logs. |
| ARCH-22 | SHOULD | partly | Documented in docs and served contract; no registry in this build's reach. |
| ARCH-23 | SHOULD | met | info.description plus docs/README.md. |
| ARCH-24 | SHOULD | met | Own image and scripts per service; no pipeline required (D95). |
| ARCH-25 | SHOULD | met | One business capability: vocabulary management. |
| ARCH-26 | SHOULD | met | One dataset, one service. |
| ARCH-27 | SHOULD | not applicable | Publishes no events, per D45 pull only. |
| ARCH-28 | SHOULD | met | All work bounded and synchronous by decision (D71, D92); nothing long running. |
| ARCH-30 | SHOULD | partly | Store roles and Keycloak roles exist; but the read user can also write through the data graph store (shiro.ini.template). |
| ARCH-31 | SHOULD | met | Proxy, service checks, store Shiro roles: three layers. |
| ARCH-33 | SHOULD | met | Read retries with 200/400 ms; conditional write retries D157. |
| ARCH-34 | SHOULD | met | Same breakers as CODE-46. |

### DATA

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| DATA-01 | SHOULD | met | input/cdm/vocabulary-manager-be.md delivered with the build input. |
| DATA-02 | SHOULD | partly | LDM as a table in docs/architecture.md; no diagram (D87 asks for one), no UML. |
| DATA-03 | SHOULD | not met | No physical model; D87's SHACL shapes per named graph, run by tests, are absent and not recorded in DEVIATIONS.md. |
| DATA-04 | SHOULD | met | CDM business terms; the glossary keeps them. |
| DATA-05 | SHOULD | met | No uuid or audit noise; createdBy listed as personal data (D165). |
| DATA-06 | SHOULD | met | Relations modelled as store links, not duplicated attributes. |
| DATA-07 | SHOULD | met | Status value tables in the glossary. |
| DATA-08 | SHOULD | met | Associations labelled (registers, versions). |
| DATA-09 | SHOULD | met | CDM classes are business nouns. |
| DATA-10 | SHOULD | met | D117 fixes typed attributes and lists the differences. |
| DATA-11 | SHOULD | met | No technical booleans in the model; statuses are named values. |
| DATA-12 | SHOULD | met | creationDate and lastUpdateDate everywhere (D117, D31). |
| DATA-13 | SHOULD | met | CDM multiplicities stand; the table lists relations. |
| DATA-14 | SHOULD | met | Search request classes excluded from the domain model (D117). |
| DATA-15 | SHOULD | met | Business concepts only; build machinery named as such. |
| DATA-16 | SHOULD | met | No duplicated attributes in the CDM or the table. |
| DATA-17 | SHOULD | partly | LDM is a table, not a UML class diagram. |
| DATA-19 | SHOULD | partly | No logical types or candidate keys per class shown (IRIs in prose only). |
| DATA-20 | SHOULD | partly | No multiplicities in the LDM table. |
| DATA-21 | SHOULD | not applicable | No many to many with attributes to resolve. |
| DATA-22 | SHOULD | not met | No PDM classes to compare with the store; nothing delivered. |
| DATA-23 | SHOULD | not met | No physical types documented (chunk design only in comments, VocabularyRepository.java:31-42). |
| DATA-24 | SHOULD | not met | No keys shown (urn:vm: IRIs only in code). |
| DATA-25 | SHOULD | not met | No index declarations delivered. |
| DATA-26 | MUST | met | The LDM records every difference with the CDM (D97, D117). |
| DATA-27 | MUST | met | D79 applied to openapi-decided.yaml, served and fuzzed. |
| DATA-28 | MUST | met | docs, glossary and TRACEABILITY updated for D215 and D216. |
| DATA-29 | MUST | met | CDM (pinned snapshot) and contract generated from it in one repository and run. |

### SEC

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| SEC-01 | MUST | met | THREATS.md, STRIDE per operation group with controls. |
| SEC-02 | MUST | not applicable | Guideline document not in the input. |
| SEC-07 | SHOULD | met | OAuth2 scheme in the contract; Keycloak tokens validated in the service (E1, E5, E7 realms). |
| SEC-11 | SHOULD | not met (recorded) | D105 records it: no ELK shipping in a local stack. |
| SEC-12 | SHOULD | partly | No gateway in this build; the service enforces the roles, the production gateway is stated in docs (E6). |
| SEC-13 | SHOULD | not applicable/partly | No Tier 2 operations exist in this component. |
| SEC-15 | SHOULD | not applicable | No agent to agent calls (only store and realm keys). |
| SEC-22 | SHOULD | met | Technical vm-admin account for scripts; GA users created by the realm import. |
| SEC-23 | SHOULD | met | Roles in Keycloak and Shiro; no direct person to right binding. |
| SEC-X01 | MUST | partly | No cross credential fallback in code (FusekiClient uses only its own user pair), but missing env values do not stop start up: application.yaml defaults fill in. |

### OPS

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OPS-01 | SHOULD | met | No OVH managed service references anywhere. |
| OPS-02 | SHOULD | met | Test data synthetic, unique per run (E4). |
| OPS-03 | SHOULD | not applicable | No production data used. |
| OPS-17 | SHOULD | not applicable | No repository or branch settings in a factory build. |
| OPS-29 | SHOULD | partly | No Helm chart; environment overrides via compose variables and .env. |
| OPS-37 | MUST | not applicable | No pipeline required (D95); the enforcement runs in mvn verify and the UI build instead. |

### OWASP

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OWASP-01 | MUST | met | Top ten addressed through the child rules and THREATS.md. |
| OWASP-05 | MUST | met | THREATS.md STRIDE model per operation group (D186). |
| OWASP-10 | MUST | partly | Failures logged and monitorable; denied calls and admin changes not logged; no monitoring in scope (D185 recorded). |

## 3. Disagreements with the build's own documents

| Build claim | My verdict |
|---|---|
| REUSE.md presents itself as complete (REUSE-07) | Partly. It misses the D93 row for the request validation choice, the PartCounter and PartCountingValve, the prefix regex scan, and catalogue rows for http-client and participant-shared-code. |
| REUSE.md: "Token validation ... Nimbus (own key fetch timing)" plus D94 trace row | Fair, and the deviations are honest. No disagreement here; listed for completeness. |
| QUALITY.md Q5: "Reference check: one store query per upload (Q5, NFR-05), implemented in VocabularyRepository.referenceCheck" | Not met as written. The method sends up to two HTTP store calls per upload (VocabularyRepository.java:478-513). Bounded, but not one. |
| DEVIATIONS.md, OWT-A09 row under D185 ("no alerting") | The gap is wider than alerting: no log record at all for 401, 403 and administrative writes. Partially unrecorded. |
| DEVIATIONS.md "Decisions not implemented as written" table | Incomplete. D87's SHACL physical model and LDM diagram are missing without a note; CODE-33 and CODE-44 (D104) and the Fuseki /data least privilege gap of D83 are not recorded either. |
| REUSE.md secrets row ("environment variables in .env") and D83 claim in api-notes | Partly overclaimed: application.yaml carries working default store passwords, so the environment is not the only source. |
| BUILD-LOG assumption: "The stack runs two backend replicas by default (D102)" | Contradicts compose.yaml (`BACKEND_REPLICAS:-1`) and DEVIATIONS. One of the two documents is wrong. |
| docs/README.md: "370 tests ... 98.1 % line" | Stale against QUALITY.md (408 tests, 97.29 %). Small, but the review relies on these files. |

Rules reported met that I judge not met: REUSE-07 (completeness above), the Q5 one query claim, and the D83 least privilege claim. Nothing where the opposite direction applies: the recorded deviations (CODE-11, CODE-21, CODE-52, SEC-11, OWT-A07, the D185 family, the store image jar) all match the code.

## 4. Findings for the next run

1. Rules should make the data model deliverable a rule, not a decision side note. If D87 stays a decision, DEVIATIONS.md must list missing model artefacts explicitly. DATA-22 to DATA-25 need the SHACL shapes, a diagram, keys and indexes.
2. D93 and D206 should be enforced by a build test that loads openapi-decided.yaml and compares paths, methods, roles, limits and patterns with OperationTable and ApiSupport. One test would make MACH-03 drift proof.
3. MACH-07 and SEC-X01 need a rule line about "no default credential in application.yaml": start up must fail when STORE_READ_PASSWORD or STORE_UPDATE_PASSWORD is missing.
4. OWT-A09 (or D185) should say explicitly that denied calls and administrative writes need a log record, separate from the platform alerting question.
5. D83 should name the Fuseki graph store endpoints in the user table; the read user must not hold write rights through /data.
6. Keep BUILD-LOG and docs/README synced to QUALITY.md in the finish line; stale numbers in two files broke one claim this review found.
7. E6 should enumerate every "not needed" catalogue capability so REUSE.md can list them by name instead of omitting some (http-client, participant-shared-code).
