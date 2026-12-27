# Design review

## In short

Scope: 160 rules with `check: review` and step 70. This was a static review of code, configuration, contracts, and documents. No services were started or stopped.

Path keys used below:

- `B/`: `backend/src/main/java/eu/europa/ec/simpl/vocabularymanager/`
- `R/`: `backend/src/main/resources/`
- `U/`: `ui/src/`
- `D/`: `docs/`
- `C/`: `config/`
- `I/`: `build/input/`

All other paths are relative to `build/work/`.

### Verdict totals

Columns are met / partly / not met / not applicable.

| Level | Rules | Met | Partly | Not met | Not applicable |
|---|---:|---:|---:|---:|---:|
| MUST | 58 | 13 | 11 | 29 | 5 |
| SHOULD | 102 | 46 | 17 | 26 | 13 |
| **Total** | **160** | **59** | **28** | **55** | **18** |

| Prefix | Rules | Met | Partly | Not met | Not applicable |
|---|---:|---:|---:|---:|---:|
| DDD | 2 | 1 | 0 | 1 | 0 |
| MACH | 6 | 2 | 2 | 2 | 0 |
| MSV | 5 | 1 | 3 | 0 | 1 |
| OWT | 6 | 0 | 3 | 3 | 0 |
| OWA | 1 | 0 | 1 | 0 | 0 |
| REUSE | 8 | 2 | 3 | 3 | 0 |
| NFR | 6 | 1 | 2 | 3 | 0 |
| PRIN | 5 | 2 | 0 | 3 | 0 |
| SOA | 1 | 0 | 0 | 1 | 0 |
| API | 21 | 11 | 3 | 2 | 5 |
| CODE | 25 | 10 | 3 | 12 | 0 |
| ARCH | 25 | 13 | 5 | 6 | 1 |
| DATA | 28 | 11 | 1 | 13 | 3 |
| SEC | 10 | 3 | 1 | 3 | 3 |
| OPS | 6 | 2 | 1 | 0 | 3 |
| OWASP | 3 | 0 | 0 | 3 | 0 |
| UX | 1 | 0 | 0 | 0 | 1 |
| SIMPL | 1 | 0 | 0 | 0 | 1 |

### Five most important findings

1. **The security baseline is not met.** HTTP is used for the UI, API, Keycloak, and store. TLS and encryption at rest are absent. Default store passwords remain in configuration, Keycloak allows every web origin, and missing outgoing credentials fall back instead of stopping startup (`R/application.yml:45-48`, `C/keycloak/simpl-realm.json:38-42`, `C/fuseki/shiro.ini.tpl:2`).

2. **Custom code replaces required reuse.** The UI implements OIDC and JWT handling itself. The backend contains hand-written Turtle scanners, N-Triples generation, query decoding, trace-context handling, and JSON serialization. The reuse record omits several catalogue decisions and does not justify all custom infrastructure (`U/auth.ts:27-68`, `B/validation/TurtleParser.java:101-268`, `D/REUSE.md:20-36`).

3. **Resource use is not consistently bounded.** The details UI loads every version into memory. Reference validation has a 5000-row limit and an unbounded subquery. HTTP responses are buffered without a byte limit. Claimed sort indexes are not present in the Fuseki configuration (`U/views/VocabularyDetailsView.vue:255-262`, `B/store/ReferenceRepository.java:121-130`, `C/fuseki/config.ttl:17-19`). Container CPU and memory limits are present.

4. **The contract, model, and implementation disagree.** The decided OpenAPI file omits decided limits and required fields. Search paging requirements contradict the implementation. The CDM and glossary are stale or incomplete. Mixed latest/version searches reuse parameter names, and the identical-version check is not repeated after a concurrency retry (`D/openapi-decided.yaml:1486-1648`, `B/store/InternalRepository.java:527-549`, `B/service/VocabularyService.java:147-205`).

5. **Security operations and recovery evidence are insufficient.** There is no threat model, no security-event logging for denials or administrative changes, and no central log collection. Raw request URIs can enter logs. Backup reads a live store, restore counts files rather than dataset contents, and full load targets are unmeasured (`scripts/backup.sh:9`, `scripts/restore.sh:21-24`, `D/QUALITY.md:7-12`).

## Verdicts

### DDD

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| DDD-03 | MUST | not met | `D/glossary.md:105-115` maps only a few schemas and names non-existent `Vocabulary` and `ValidationWarning` schemas. Many of the 28 schemas in `D/openapi-decided.yaml:1355-1936` are absent. |
| DDD-14 | MUST | met | Internal content-URL translation is centralized in `B/validation/ValidationService.java:127-187`. The API does not expose Schema Manager or EDC model terms. |

### MACH

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| MACH-01 | SHOULD | partly | Separate images exist in `backend/Dockerfile:1-7` and `ui/Dockerfile:1-16`, but `stack.sh:147-156` deploys them together and `U/auth.ts:3-7` fixes the UI to a local identity provider. |
| MACH-02 | MUST | met | Components use published REST and SPARQL HTTP interfaces (`U/api.ts:103-225`, `B/store/StoreClient.java:180-200`). No other component's classes or database are accessed. |
| MACH-03 | MUST | not met | Decided limits are missing from `D/openapi-decided.yaml:1486-1648`. Search responses omit links required by `D/openapi-decided.yaml:1754-1761` (`B/service/VocabularyService.java:366-367`). |
| MACH-06 | SHOULD | met | Writes use store-side conditions rather than an in-process lock (`B/service/VocabularyService.java:163-205`). The key cache is rebuildable (`B/security/KeyManager.java:29-33`). |
| MACH-07 | MUST | not met | Keycloak is hard-coded in `U/auth.ts:3-7`. Default store passwords are present in `R/application.yml:46-48`. |
| MACH-09 | SHOULD | partly | Containers and resource limits exist, but `R/application.yml:1-61` has no graceful-shutdown configuration. Store and Keycloak remain single instances (`docker-compose.yml:45-115`). |

### MSV

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| MSV-02 | MUST | met | The backend accesses its store through its own repository and HTTP client (`B/store/InternalRepository.java:14-20`). The store volume is mounted only by the store and operational scripts (`docker-compose.yml:61-65`). |
| MSV-04 | MUST | not applicable | D45 chooses pull only and publishes no events (`I/decisions/decisions.md:112`). There are no event consumers. |
| MSV-06 | MUST | partly | Store calls have timeouts, bounded retries, backoff, and 503 mapping (`B/store/StoreClient.java:48-75`). Key fetching has no retry (`B/security/KeyManager.java:59-87`). |
| MSV-09 | MUST | partly | The backend creates, logs, returns, and forwards correlation IDs (`B/web/PreDispatchFilter.java:69-74`, `B/store/StoreClient.java:194-198`). nginx and Fuseki logs do not contain them (`ui/nginx-main.conf:13-14`, `C/fuseki/log4j2.properties:12`). |
| MSV-10 | SHOULD | partly | Backend JSON logs and per-operation metrics exist (`R/logback-spring.xml:3-17`, `B/metrics/MetricsRecorder.java:31-75`). Proxy and store logs are unstructured, and metric maps are unsynchronized (`B/metrics/MetricsRecorder.java:19-21`). |

### OWT

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OWT-A02 | MUST | not met | Keycloak `webOrigins` includes `"+"`, allowing every origin (`C/keycloak/simpl-realm.json:38-42`). Error bodies themselves are generic. |
| OWT-A04 | MUST | not met | Fuseki SSL is disabled (`C/fuseki/shiro.ini.tpl:2`), store and identity URLs use HTTP (`docker-compose.yml:17-18,120-121`), and default passwords exist (`R/application.yml:46-48`). No at-rest encryption is configured. |
| OWT-A07 | MUST | partly | Nimbus verifies signature, issuer, audience, and expiry (`B/security/TokenAuthenticator.java:39-57,85-93`). No repeated-failure limit exists in the delivered stack (`B/web/PreDispatchFilter.java:141-149`). |
| OWT-A08 | MUST | partly | Images are digest-pinned and npm packages have integrity hashes (`docker-compose.yml:46,86`, `ui/package-lock.json:36-40`). Restore selects and extracts a backup without a checksum or signature (`scripts/restore.sh:5-23`). |
| OWT-A09 | MUST | not met | Authentication and authorization failures return without a security log (`B/web/PreDispatchFilter.java:141-190`). Administrative writes only set MDC values and emit no audit event (`B/service/VocabularyService.java:99-135`). |
| OWT-A10 | MUST | partly | Conditional store updates are atomic and routing defaults to deny (`B/store/InternalRepository.java:223-270`, `B/web/Operations.java:51-240`). The identical-version check is outside the retry loop, allowing a duplicate after concurrent creation (`B/service/VocabularyService.java:147-205`). |

### OWA

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OWA-API8 | SHOULD | partly | The contract declares HTTPS and nginx sets CSP and nosniff (`D/openapi-decided.yaml:17-19`, `ui/nginx.conf:48-49`). Runtime URLs are HTTP, Keycloak origins are unrestricted, and the contract does not state complete header and CORS rules. |

### REUSE

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| REUSE-01 | MUST | not met | Backend token cryptography uses Nimbus, but the UI implements JWT decoding, PKCE, login, refresh, and token exchange itself (`U/auth.ts:27-68,111-234`). |
| REUSE-02 | SHOULD | not met | Hand-written Turtle scanners (`B/validation/TurtleParser.java:101-268`), N-Triples output (`B/validation/ValidationService.java:430-477`), percent decoding (`B/web/QuerySupport.java:115-153`), and JSON string building (`B/web/ProblemErrorReportValve.java:48-50`) replace established format libraries. |
| REUSE-03 | SHOULD | partly | Fuseki, Keycloak, and nginx are reused (`docker-compose.yml:45-116,159-189`). A custom JWKS cache and fetch coordinator is implemented in `B/security/KeyManager.java:29-33,44-91`. |
| REUSE-04 | MUST | met | The component uses OpenAPI, OAuth2/OIDC, JSON, RFC 9457 problem details, HTTP, and SPARQL (`D/openapi-decided.yaml:1,20-21`, `B/problem/ProblemException.java:85-95`). No proprietary protocol or event envelope was found. |
| REUSE-05 | SHOULD | partly | The catalogue offers `simpl-http-client` and participant libraries (`I/reuse-catalogue.yaml:72-88`), while the code uses Java `HttpClient` and custom UI authentication. E6's reason says there are no outgoing calls except realm keys, overlooking store calls (`I/decisions/decisions.md:554`). Other non-reuse reasons are recorded. |
| REUSE-06 | SHOULD | partly | Circuit breaking is named (`D/REUSE.md:12`). The notes do not name optimistic concurrency or bulkhead patterns and their locations for conditional writes and upload slots (`B/service/VocabularyService.java:163-205`, `B/web/PreDispatchFilter.java:47-62`). |
| REUSE-07 | MUST | not met | `D/REUSE.md:20-36` has custom-component rows but omits catalogue decisions for OpenBao, messaging, object storage, connector, `simpl-http-client`, and participant shared code named in E6 (`I/decisions/decisions.md:554`). |
| REUSE-09 | SHOULD | met | Dependencies are declared through Maven and npm (`backend/pom.xml:39-111`, `ui/package.json:17-40`). No patched or forked framework source was found. |

### NFR

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| NFR-05 | SHOULD | not met | The UI accumulates all version pages (`U/views/VocabularyDetailsView.vue:255-262`). Reference lookup has an unbounded subquery and `LIMIT 5000` (`B/store/ReferenceRepository.java:121-130`), and HTTP responses are buffered without a byte cap (`B/store/StoreClient.java:203-205`). Container limits are present. |
| NFR-06 | MUST | partly | Availability, RTO, and RPO are stated (`I/decisions/decisions.md:187`) and a round trip is reported (`D/BUILD-LOG.md:17`). Backup archives a live store (`scripts/backup.sh:9`), and restore checks file count rather than dataset contents (`scripts/restore.sh:21-24`). |
| NFR-08 | SHOULD | partly | Backend JSON logs, metrics, and trace forwarding exist. nginx logs lack structure and correlation (`ui/nginx-main.conf:13-14`), and metric maps are unsynchronized (`B/metrics/MetricsRecorder.java:19-21,52-75`). |
| NFR-11 | SHOULD | not met | The UI image bakes in localhost identity and CSP URLs (`U/auth.ts:3-7`, `ui/nginx.conf:48`). The example schedule also fixes host paths (`scripts/backup.cron.example:2-3`). |
| NFR-12 | SHOULD | met | Q1, Q4, D99, and D189 state users, request rates, data volume, and two or more backends (`I/decisions/decisions.md:185-188,263,484`). Store-side conditions support multiple instances (`B/store/InternalRepository.java:246-247`). |
| NFR-13 | MUST | not met | Full-load response and throughput targets are unmeasured, Q4 has no load scripts, and Q5 has no numeric method-complexity limit or mutation result (`D/QUALITY.md:7-12`). `D/BUILD-LOG.md:1-17` contains no per-operation load measurements. |

### PRIN

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| PRIN-01 | MUST | not met | Micrometer Tracing is already a dependency (`backend/pom.xml:57-59`), yet custom trace context classes recreate its function (`B/security/TraceContextFactory.java:10-47`). Custom format handlers add further unnecessary complexity. |
| PRIN-02 | MUST | not met | Actuator exposes `info` and generic `metrics` beyond the decided health and Prometheus capabilities (`R/application.yml:24-28`). `ui/package.json:9` adds an untraced `build:only` command. |
| PRIN-03 | SHOULD | met | No unjustified single-implementation interface was found. `TimeProvider` is a test seam (`B/domain/TimeProvider.java:8-22`), and the exception base is required by D104. |
| PRIN-05 | MUST | not met | Environment-specific identity and redirect URLs are constants in `U/auth.ts:3-7`, `ui/nginx.conf:48`, and `C/keycloak/simpl-realm.json:34-42`. |
| PRIN-06 | MUST | met | Defaults exist throughout `R/application.yml:2-61` and compose. Required secrets are the specification's exception and are created by `stack.sh:17-31`. |

### SOA

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| SOA-05 | SHOULD | not met | Store failures map to 503 and cached keys survive an identity outage (`B/store/StoreClient.java:64-73`, `B/security/KeyManager.java:47-50`). Operations other than health do not document dependency behaviour or 503 in `D/openapi-decided.yaml:73-136`. |

### API

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| API-01 | MUST | partly | A CDM covers the core entities (`I/cdm/vocabulary-manager-be.md:52-161`). No updated CDM accompanies `D/openapi-decided.yaml`, and the input CDM lacks decided `createdBy` and warning-code changes (`I/cdm/vocabulary-manager-be.md:62-94,131-136`). |
| API-02 | SHOULD | not met | Business schemas are redefined locally without CDM references (`D/openapi-decided.yaml:1761-1936`). `D/LDM.md:7-15` is a separate mapping with different names and attributes. |
| API-03 | SHOULD | met | The input contract is frozen source predating implementation (`I/specs/README.md:3,10`). No springdoc or contract generator is present in `backend/pom.xml:39-111`. |
| API-10 | SHOULD | met | Collection and search paths use plural nouns, including `/vocabularies`, `/external-vocabularies`, `/versions`, and `/searches` (`D/openapi-decided.yaml:59-365`). |
| API-11 | SHOULD | met | GET reads, POST creates or performs documented batch queries, PATCH changes status, and DELETE removes external registrations (`D/openapi-decided.yaml:137-265,311-364,1033-1064`). |
| API-15 | SHOULD | met | Exposed property names use American English (`D/openapi-decided.yaml:1761-1936`). |
| API-19 | SHOULD | met | Names such as `contentHref`, `latestVersionHref`, `validationWarnings`, and `createdBy` express business meaning (`D/openapi-decided.yaml:1761-1888`). |
| API-22 | SHOULD | partly | Business examples are realistic (`D/openapi-decided.yaml:93-108`), but OAuth authorization and token URLs remain `auth.example.com` placeholders (`D/openapi-decided.yaml:1072-1073`). |
| API-28 | SHOULD | met | Paths represent collections, documents, content, health, and search controllers (`D/openapi-decided.yaml:29-1064`). |
| API-30 | SHOULD | met | Details follow `/vocabularies/{vocabularyName}` and nested version forms (`D/openapi-decided.yaml:266-365,499-616`). Content is a separate representation. |
| API-35 | SHOULD | not met | UI requests set Authorization but no Accept header (`U/api.ts:49-65`). Store updates also omit Accept (`B/store/StoreClient.java:185-193`). |
| API-49 | SHOULD | partly | `info.description` states a business purpose but adds build-decision identifiers and omits external vocabulary management (`D/openapi-decided.yaml:4-8`). |
| API-50 | SHOULD | not applicable | Vocabulary identity is the standardized business name, not a generic technical ID (`I/decisions/decisions.md:78`, `D/glossary.md:11`). API-55 applies instead. |
| API-51 | SHOULD | met | References use relation names such as `contentHref` and `latestVersionHref` (`D/openapi-decided.yaml:1764-1770,1806-1808`). |
| API-54 | SHOULD | not applicable | No standalone identifier schema types exist. Name and version identifiers are inline properties (`D/openapi-decided.yaml:1771-1779`). |
| API-55 | SHOULD | met | Standard business identifiers `name`, `version`, and `namespaceUri` are retained (`D/glossary.md:11-13,28`). |
| API-58 | SHOULD | met | Status and sort parameters declare enums (`D/openapi-decided.yaml:1108-1165,1481-1485`). |
| API-60 | SHOULD | met | A read-only YAML scan found all 19 request bodies and all path parameters explicitly marked required. Examples are at `D/openapi-decided.yaml:142-147,1078-1097`. |
| API-62 | MUST | not applicable | No Kafka producer or consumer exists; D45 selects pull only (`I/decisions/decisions.md:112`). |
| API-79 | SHOULD | not applicable | No Kafka topics are defined. |
| API-80 | SHOULD | not applicable | No shared development cluster or Kafka topic configuration exists. |

### CODE

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| CODE-06 | MUST | not met | `PreDispatchFilter.doFilterInternal` mixes tracing, routing, authentication, negotiation, limits, and metrics (`B/web/PreDispatchFilter.java:65-200`). `semanticErrors` implements S1 through S6 together (`B/validation/ValidationService.java:220-315`). |
| CODE-09 | MUST | not met | `referenceErrorsAndWarnings` merges different behaviour selected by nullable error and warning lists (`B/validation/ValidationService.java:98-104,317-408`). |
| CODE-11 | MUST | not met | Services depend on concrete repositories, validation, request support, and store clients (`B/service/VocabularyService.java:36-50`, `B/store/InternalRepository.java:15-19`). |
| CODE-14 | MUST | met |Identifiers in backend and UI code are English, for example `OperationDef`, `VocabularyFilter`, and `TraceContext` (`B/web/Operations.java:30-47`). |
| CODE-15 | MUST | met | Reviewed comments are English (`B/validation/TurtleParser.java:35-45`, `B/security/TokenAuthenticator.java:107-109`). |
| CODE-16 | MUST | partly | Names and packages are generally clear, but 488-line validation and 575-line repository classes, plus duplicated route tables, reduce readability (`B/validation/ValidationService.java`, `B/store/InternalRepository.java`, `B/web/Operations.java:51-240`, `ui/nginx.conf:1-16`). |
| CODE-17 | MUST | met | Public names are descriptive, including `OperationDef`, `VocabularyFilter`, and `NewVersionData` (`B/web/Operations.java:30-47`, `B/store/InternalRepository.java:22-42`). |
| CODE-20 | MUST | not met | Logs cover unexpected technical failures but not denials, validation outcomes, or administrative actions needed to diagnose production behaviour (`B/web/PreDispatchFilter.java:141-190`, `B/service/VocabularyService.java:99-135`). |
| CODE-21 | SHOULD | not met | Logging uses Logback and Logstash rather than the shared Log4J wrapper (`R/logback-spring.xml:3-17`). D105 records the deviation (`D/DEVIATIONS.md:6`). |
| CODE-24 | MUST | met | Existing error and warning levels fit unexpected failures and failed key fetching (`B/store/StoreClient.java:68-73`, `B/security/KeyManager.java:81-86`). |
| CODE-25 | SHOULD | met | Error level is restricted to unexpected request, store, and server failures requiring investigation (`B/web/PreDispatchFilter.java:187-190`, `B/problem/ProblemHandler.java:46-49`). |
| CODE-30 | SHOULD | partly | Backend request logs receive trace, correlation, and operation MDC (`B/web/PreDispatchFilter.java:69-74,138-140`). nginx and Fuseki logs lack equivalent context (`ui/nginx-main.conf:13-14`). |
| CODE-32 | SHOULD | not met | Raw request URIs are logged (`B/web/PreDispatchFilter.java:188`, `B/problem/ProblemHandler.java:48`). nginx logs `remote_user` and the full request (`ui/nginx-main.conf:13`), allowing personal data into logs. |
| CODE-33 | SHOULD | not met | `ProblemException` and store exceptions extend `RuntimeException` directly rather than a shared base hierarchy (`B/problem/ProblemException.java:7`, `B/store/StoreClientException.java:3`). |
| CODE-34 | MUST | met | A global advice handles controller exceptions, while filter and connector paths preserve the same problem+json form (`B/problem/ProblemHandler.java:17-58`, `B/web/ProblemWriter.java:23-35`). |
| CODE-35 | MUST | met | The strategy covers application exceptions, framework exceptions through `Exception`, Nimbus failures, HTTP failures, and store failures (`B/problem/ProblemHandler.java:46-49`, `B/security/TokenAuthenticator.java:59-63`, `B/store/StoreClient.java:64-74`). |
| CODE-36 | MUST | met | `ProblemException` carries status, type, title, and detail (`B/problem/ProblemException.java:33-50,85-95`). Store exceptions have explicit 500 or 503 mappings (`B/store/StoreClient.java:64-74,109-119`). |
| CODE-44 | SHOULD | not met | Error codes are free-text String constants rather than category enums (`B/problem/ProblemException.java:8-19`). |
| CODE-45 | SHOULD | not met | The backend publishes a direct host port (`docker-compose.yml:122-123`). The UI uses nginx, not Spring Cloud Gateway (`ui/nginx.conf:117-125`). |
| CODE-46 | SHOULD | met | Store calls and key fetching use Resilience4j breakers (`B/store/StoreClient.java:48-50,77-79,106-108`, `B/security/KeyManager.java:59-60`). |
| CODE-48 | SHOULD | met | Collaborators are constructor-injected (`B/service/VocabularyService.java:42-50`, `B/web/VocabularyController.java:39-53`). |
| CODE-50 | SHOULD | not met | Logging goes to console and Docker `json-file`; no central collector or shipping configuration exists (`R/logback-spring.xml:3-21`, `docker-compose.yml:3-7`). |
| CODE-52 | SHOULD | not met | The JSON provider list is custom and no Simpl LogWrapper dependency exists (`R/logback-spring.xml:4-16`, `backend/pom.xml:39-111`). |
| CODE-54 | MUST | not met | Formatters are configured (`backend/pom.xml:119-137`, `ui/package.json:8-15`), but the method, dependency, and exception rule failures above remain. |
| CODE-55 | SHOULD | partly | Java and TypeScript have format and lint checks. Shell, YAML, and Dockerfiles have no configured shellcheck, yamllint, or hadolint checks (`stack.sh`, `scripts/`, `docker-compose.yml`). |

### ARCH

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| ARCH-01 | SHOULD | met | Store and identity dependencies are explicit component infrastructure (`docker-compose.yml:45-137`). No hidden central business-data owner was found beyond the specified governance model. |
| ARCH-02 | MUST | met | Consumers depend on the published REST contract rather than implementation classes (`D/openapi-decided.yaml:29-1064`, `U/api.ts:103-225`). |
| ARCH-04 | SHOULD | met | Runtime dependencies are limited to the required store and identity provider (`docker-compose.yml:45-137`). No broker, object store, or connector was added. |
| ARCH-05 | SHOULD | met | API schemas expose business metadata and content, not receipts, write IDs, or Base64 storage fields (`D/openapi-decided.yaml:1761-1936`, `D/physical-model.md:10`). |
| ARCH-07 | MUST | not met | The delivered shape has one store, one Keycloak, one UI, and one default backend, with no replica configuration (`docker-compose.yml:45-189`). |
| ARCH-08 | SHOULD | met | The build includes EUPL 1.2 (`LICENSE:1-29`) and declares it in the contract (`D/openapi-decided.yaml:10-12`). |
| ARCH-09 | SHOULD | met | The stack uses open products and libraries without a cloud-vendor SDK or managed-service dependency (`backend/pom.xml:39-111`, `ui/package.json:17-40`). |
| ARCH-11 | SHOULD | met | Generic vocabulary search and content operations can be reused by other consumers (`D/openapi-decided.yaml:200-265,616-950`). |
| ARCH-13 | SHOULD | met | README and OpenAPI describe purpose, protocol, and interface without requiring participant internals (`README.md:1-4`, `D/openapi-decided.yaml:2-29`). |
| ARCH-14 | SHOULD | partly | CPU and memory limits are configurable (`docker-compose.yml:38-42,79-83,110-114,185-189`), but resource requests are absent. |
| ARCH-17 | MUST | not met | HTTP, disabled store SSL, default credentials, and absent at-rest encryption fail confidentiality (`C/fuseki/shiro.ini.tpl:2`, `R/application.yml:46-48`). |
| ARCH-18 | MUST | partly | Validation, SHA-256, and atomic conditional writes protect local integrity (`B/service/VocabularyService.java:446-452`, `B/store/InternalRepository.java:223-270`). HTTP store and identity channels lack transport integrity (`docker-compose.yml:17-18,120-121`). |
| ARCH-19 | MUST | not met | Single instances remain (`docker-compose.yml:45-189`). Backup reads live files (`scripts/backup.sh:9`), and restore validates only file count (`scripts/restore.sh:21-24`). |
| ARCH-20 | MUST | not met | `createdBy` email is stored and exposed (`B/domain/Models.java:8-17`), but `D/LDM.md:9-11` does not mark it personal as D165 requires. Transport and storage are unencrypted, and raw URIs can be logged. |
| ARCH-22 | SHOULD | not met | Compose contains only store, Keycloak, backends, and UI (`docker-compose.yml:44-200`). No service-registry or catalogue registration exists. |
| ARCH-23 | SHOULD | met | Business purpose and technical interface are described in `README.md:1-4` and `D/openapi-decided.yaml:2-29`. |
| ARCH-24 | SHOULD | partly | Backend and UI have separate images, but one script and compose deploy them together (`stack.sh:147-156`). No per-service pipeline or Helm chart exists. |
| ARCH-25 | SHOULD | met | Internal and external vocabularies, versioning, and reference validation form one vocabulary-management capability (`I/cdm/vocabulary-manager-be.md:7-10`). |
| ARCH-26 | SHOULD | met | The backend uses its own store through SPARQL and the UI uses REST (`B/store/StoreClient.java:180-200`, `U/api.ts:103-225`). No shared database was found. |
| ARCH-27 | SHOULD | not met | No events or AsyncAPI contract exist. D45 explicitly chooses pull only even though consumers need publication and deprecation state (`I/decisions/decisions.md:112`). |
| ARCH-28 | SHOULD | not applicable | Creation, search, and status operations require an immediate answer (`D/openapi-decided.yaml:137-265`). Backup and compaction already have scheduled scripts (`scripts/backup.cron.example:1-3`). |
| ARCH-30 | SHOULD | partly | Operations default to explicit roles and store users are separated (`B/web/Operations.java:51-240`, `C/fuseki/shiro.ini.tpl:6-24`). Read and update users can also start compaction (`C/fuseki/shiro.ini.tpl:20-21`). |
| ARCH-31 | SHOULD | met | The service validates tokens, roles, and input itself (`B/web/PreDispatchFilter.java:141-180`). The store is internal and the proxy blocks actuator paths (`docker-compose.yml:195-200`, `ui/nginx.conf:107-115`). |
| ARCH-33 | SHOULD | partly | Store reads and conditional writes retry with backoff (`B/store/StoreClient.java:51-60`, `B/service/VocabularyService.java:201-203,435-443`). Key fetching does not retry (`B/security/KeyManager.java:59-87`). |
| ARCH-34 | SHOULD | met | Store and key-fetch calls are protected by configured circuit breakers (`B/config/ResilienceConfig.java:20-33`, `B/store/StoreClient.java:48-50`). |

### DATA

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| DATA-01 | SHOULD | met | A CDM with a Mermaid class diagram exists (`I/cdm/vocabulary-manager-be.md:52-129`). |
| DATA-02 | SHOULD | met | An LDM with tables and a class diagram exists (`D/LDM.md:5-43`). |
| DATA-03 | SHOULD | not met | `D/physical-model.md:1-12` is text only. The SHACL file contains shapes but no physical-model diagram (`D/shacl/vocabulary-shapes.ttl:1-44`). |
| DATA-04 | SHOULD | not met | The CDM includes API search-request mechanics and warning-storage behaviour rather than only business concepts (`I/cdm/vocabulary-manager-be.md:96-103,147-161`). |
| DATA-05 | SHOULD | met | Date fields have explicit business-event meaning, and the CDM diagram contains no UUID or password attributes (`I/cdm/vocabulary-manager-be.md:58-103,143-145`). |
| DATA-06 | SHOULD | not met | `latestVersion` is both an attribute and the target of the version association (`I/cdm/vocabulary-manager-be.md:65,119`). |
| DATA-07 | SHOULD | met | Status and warning value sets are listed (`I/cdm/vocabulary-manager-be.md:131-136`). |
| DATA-08 | SHOULD | met | Associations use verb labels such as `creates and manages`, `registers`, `has versions`, and `resolves` (`I/cdm/vocabulary-manager-be.md:116-128`). |
| DATA-09 | SHOULD | met | CDM concepts are UML classes with noun names (`I/cdm/vocabulary-manager-be.md:58-114`). API-mechanics concerns are recorded under DATA-14. |
| DATA-10 | SHOULD | met | CDM attributes do not declare physical types such as `int` or `varchar` (`I/cdm/vocabulary-manager-be.md:58-103`). |
| DATA-11 | SHOULD | met | No technical boolean flag appears in the CDM class attributes (`I/cdm/vocabulary-manager-be.md:58-103`). |
| DATA-12 | SHOULD | met | `creationDate` and `lastUpdateDate` name business events rather than generic timestamps (`I/cdm/vocabulary-manager-be.md:62-79`). |
| DATA-13 | SHOULD | met | Every CDM association shows multiplicity at both ends (`I/cdm/vocabulary-manager-be.md:116-128`). |
| DATA-14 | SHOULD | not met | `VocabularySearch` and `ExternalVocabularySearch` are explicitly request classes (`I/cdm/vocabulary-manager-be.md:96-103,147-148`). |
| DATA-15 | SHOULD | not met | Business entities are mixed with API search mechanics and storage behaviour (`I/cdm/vocabulary-manager-be.md:96-103,161`). |
| DATA-16 | SHOULD | not met | `latestVersion` duplicates the version relationship as an attribute (`I/cdm/vocabulary-manager-be.md:65,119`). |
| DATA-17 | SHOULD | met | The LDM uses Mermaid `classDiagram` notation (`D/LDM.md:17-43`). |
| DATA-19 | SHOULD | not met | LDM attributes lack per-attribute logical types, and warning and search rows lack candidate keys (`D/LDM.md:7-15`). The general note at line 53 does not supply them. |
| DATA-20 | SHOULD | partly | Diagram associations have multiplicities (`D/LDM.md:41-42`), but external, receipt, warning, and search relations in the table do not (`D/LDM.md:11-15`). |
| DATA-21 | SHOULD | not applicable | No many-to-many association carrying its own data appears in `D/LDM.md:17-43`. |
| DATA-22 | SHOULD | not applicable | The store uses RDF named graphs, not tables (`D/physical-model.md:3-8`). SHACL is delivered instead of a relational UML table model. |
| DATA-23 | SHOULD | not applicable | There are no relational columns to compare. Some SHACL properties declare XSD datatypes (`D/shacl/vocabulary-shapes.ttl:7-38`). |
| DATA-24 | SHOULD | not met | Neither `D/physical-model.md:5-12` nor the SHACL shapes declare primary and foreign keys corresponding to the LDM identifiers. |
| DATA-25 | SHOULD | not met | `D/physical-model.md:12` claims name, date, status, and alias indexes, but `C/fuseki/config.ttl:17-19` configures only TDB2 location and union default graph. |
| DATA-26 | MUST | not met | `createdBy` is added in `D/LDM.md:9-11` but absent from the input CDM classes (`I/cdm/vocabulary-manager-be.md:62-94`). Warning codes also differ (`D/LDM.md:49`, `I/cdm/vocabulary-manager-be.md:135`). |
| DATA-27 | MUST | not met | D79 requires decided contract changes (`I/decisions/decisions.md:177`), but length limits, maximum items, integer formats, and additional-property rules remain missing in `D/openapi-decided.yaml:1486-1648`. |
| DATA-28 | MUST | not met | `D/glossary.md:105-115` has incomplete and incorrect schema mappings. External SHACL shapes omit alias, source, and description properties present in `D/LDM.md:11` (`D/shacl/vocabulary-shapes.ttl:30-38`). |
| DATA-29 | MUST | not met | Input CDM warning codes, decided OpenAPI codes, and LDM differences conflict (`I/cdm/vocabulary-manager-be.md:135`, `D/openapi-decided.yaml:1459-1469`, `D/LDM.md:49-57`). There is no single versioned source of truth. |

### SEC

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| SEC-01 | MUST | partly | Access and platform security decisions exist (`I/decisions/decisions.md:54-56,480-482`). The required `THREATS.md` and a build security-design section are absent (`I/decisions/decisions.md:481`). |
| SEC-02 | MUST | not applicable | The Secure Development Guideline is not present in the input. The rule's own hint says it cannot be checked until available. |
| SEC-07 | SHOULD | met | Keycloak uses OpenID Connect (`C/keycloak/simpl-realm.json:23-33`), and the backend validates its tokens with Nimbus (`B/security/TokenAuthenticator.java:39-57,85-93`). |
| SEC-11 | SHOULD | not met | No ELK shipping or central monitoring configuration exists (`docker-compose.yml:3-7,44-200`). D105 records the deviation. |
| SEC-12 | SHOULD | not met | No Spring Cloud Gateway routes or rules exist in `docker-compose.yml:44-200`. The backend is directly published at `docker-compose.yml:122-123`. |
| SEC-13 | SHOULD | not applicable | No Tier 2 agent-to-agent operation is in scope; D45 defines pull through the Tier 1 API (`I/decisions/decisions.md:112`). |
| SEC-15 | SHOULD | not applicable | No agent-to-agent HTTP call exists. Store and identity calls are infrastructure calls (`B/store/StoreClient.java:180-200`, `B/security/KeyManager.java:93-108`). |
| SEC-22 | SHOULD | met | Installation creates technical Fuseki and Keycloak administrator accounts from environment values (`stack.sh:22-29`, `docker-compose.yml:94-95`). |
| SEC-23 | SHOULD | met | Rights are assigned to realm roles and roles to users (`C/keycloak/simpl-realm.json:11-19,374-429`), then checked by the backend (`B/web/PreDispatchFilter.java:141-149`). |
| SEC-X01 | MUST | not met | Store calls use separate Basic credentials rather than forwarding the caller token (`B/store/StoreClient.java:181-188`). However, missing outgoing passwords have defaults and no startup validation (`R/application.yml:45-48`, `B/config/VocabularyManagerProperties.java:27-53`). |

### OPS

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OPS-01 | SHOULD | met | No OVH managed-service reference exists. Fuseki and Keycloak run as local products (`docker-compose.yml:45-116`). |
| OPS-02 | SHOULD | met | Test users and vocabulary data are synthetic (`C/keycloak/simpl-realm.json:374-429`, `smoke.sh:40-51`). |
| OPS-03 | SHOULD | not applicable | No production-derived dataset is used; the supplied fixtures are synthetic. |
| OPS-17 | SHOULD | not applicable | The workspace has no Git metadata or protected-branch settings to review. |
| OPS-29 | SHOULD | not applicable | This compose profile has no component or agent Helm charts. Compose environment overrides exist at `docker-compose.yml:9-25`, but the chart-specific rule does not apply. |
| OPS-37 | MUST | partly | Spotless and npm lint/format checks exist (`backend/pom.xml:119-137`, `ui/package.json:8-15`). No pipeline definition or first-version history is present to prove enforcement from the first pipeline version. |

### OWASP

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| OWASP-01 | MUST | not met | Secure defaults, transport protection, and security logging fail (`C/keycloak/simpl-realm.json:38-42`, `C/fuseki/shiro.ini.tpl:2`, `B/web/PreDispatchFilter.java:141-190`). |
| OWASP-05 | MUST | not met | D186 requires `THREATS.md` (`I/decisions/decisions.md:481`), but no threat model exists in `D/`. |
| OWASP-10 | MUST | not met | Login failures, access denials, and validation failures are not logged as security events (`B/web/PreDispatchFilter.java:141-190`). Metrics only count generic statuses (`B/metrics/MetricsRecorder.java:42-49`). |

### UX

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| UX-01 | MUST | not applicable | The established UX guidelines and Figma design are unavailable (`I/specs/README.md:20`). `ui/UI-NOTES.md:1-20` records decisions, not the missing guidelines. |

### SIMPL

| Rule | Level | Verdict | Evidence |
|---|---|---|---|
| SIMPL-S01 | MUST | not applicable | No Tier 2 participant channel exists in this build. D45 defines pull through the Tier 1 API (`I/decisions/decisions.md:112`). |

## Disagreements with the build's own documents

The three documents do not provide a rule-by-rule met verdict matrix. The table therefore separates direct contradictions from deviations that are missing by omission. Silence is not treated as proof of a writer verdict.

| Rule or topic | Writer's position | Independent verdict |
|---|---|---|
| REUSE-05, REUSE-06, REUSE-07 | `D/REUSE.md:20-36` presents the custom-component record as the D93 reuse account. | **REUSE-07 not met; REUSE-05 and REUSE-06 partly.** Catalogue decisions are incomplete, and recurring concurrency and bulkhead problems are not named as patterns with locations. |
| REUSE-01 | `D/REUSE.md:36` accepts custom `auth.ts` because it avoids another runtime package. | **Not met.** Avoiding a package does not satisfy the rule against own login and JWT handling. |
| NFR-05 | `D/QUALITY.md:7` and `D/physical-model.md:12` claim bounded queries and indexes. | **Not met.** The UI loads all versions, reference lookup allows 5000 rows and has an unbounded subquery, and sort indexes are not configured. |
| MACH-03, DATA-27 | `D/DEVIATIONS.md:12` says the D79 adjustments are applied. | **Not met.** Multiple decided limits and required fields are absent, and search paging requirements contradict runtime responses. |
| OWT-A04, OWT-A07, OWT-A09, ARCH-17, ARCH-27, CODE-11, SEC-X01 | `D/DEVIATIONS.md` omits the deviations required by D164, D185, D135, and D45, and does not record the credential fallback. | **Not met or partly as listed above.** These are not documented as open MUST rule deviations. |
| NFR-06 | `D/QUALITY.md:9` and `D/BUILD-LOG.md:17` present backup and restore as satisfying recovery. | **Partly.** A round trip is reported, but live-file backup and file-count validation do not establish a consistent dataset restore. |
| NFR-13 | `D/QUALITY.md:5-12` presents the Q1 to Q6 summary as the quality account. | **Not met.** Full-load measurements and a numeric complexity limit are missing. Stated coverage percentages reproduce correctly, but the reported raw counts are stale: the CSV contains 2708/2884 lines and 1252/1583 branches. |
| CODE-06, NFR-13 | `D/QUALITY.md:11` says method complexity is kept small and cites coverage as evidence. | **Not met.** Coverage is not a complexity limit, and `PreDispatchFilter` and `semanticErrors` combine many responsibilities. |
| CODE-32 | `D/SECURITY-SCAN.md:31` says nginx logs only method, path, status, bytes, referrer, and user agent. | **Not met.** `ui/nginx-main.conf:13` also logs `remote_addr`, `remote_user`, time, and the full request. |
| MSV-09, CODE-30 | `D/DEVIATIONS.md:18` says JSON lines carry the token subject. | **Not supported.** MDC setup contains trace, correlation, operation, vocabulary, and version, but no subject or user ID (`B/web/PreDispatchFilter.java:69-74,138-140,195-199`). |
| MACH-03 | `D/BUILD-LOG.md:7` says multipart empty-name handling was fixed. | **Not met against D121.** `B/web/FormSupport.java:184-190` treats an empty name as unknown instead of ignoring the part. |
| MACH-06, ARCH-07, NFR-12 | `D/QUALITY.md:8` relies on D81 and calls one backend the accepted deployment shape. | **Mixed.** D81 was withdrawn by D82 and D102. MACH-06 is **met** because business writes have no local lock state. ARCH-07 is **not met** because the delivered dependencies remain single points of failure. NFR-12 is **met** from D99 and D189, although the quality document is stale. |
| DATA-22, DATA-23 | The physical-model deliverable could be read as an attempt to satisfy relational PDM rules. | **Not applicable rather than not met.** This store has RDF graphs, not tables or columns. DATA-24 and DATA-25 still apply to identifiers and access structures. |

## Findings for the next run

1. **Resolve rule conflicts in the brief.** D35 requires loading all versions, D45 rejects events, D135 permits concrete dependencies, D164 omits failure limiting, and D185 accepts plain HTTP. These conflict with NFR-05, ARCH-27, CODE-11, OWT-A07, OWT-A04, and ARCH-17. The next brief must state which environment and rule takes precedence. Provisional decisions must not silently waive MUST rules.

2. **Require a real self-assessment matrix.** `DEVIATIONS.md`, `REUSE.md`, and `QUALITY.md` should list every reviewed rule, its verdict, evidence, and every open deviation. Remove the withdrawn D81 statement and regenerate numerical claims from reports.

3. **Make the reuse catalogue executable.** Include the actual available OIDC client, Spring Security, Micrometer Tracing, HTTP client, participant shared code, and UI artifacts. Require one row per catalogue capability with reused product or a technical reason. Name circuit breaker, retry, bulkhead, repository, and optimistic-concurrency patterns and their locations.

4. **Create one contract and model source of truth.** Update CDM, LDM, glossary, SHACL, and OpenAPI together. Generate the operation table from the contract or test every route, role, parameter, limit, and response against it. Add mixed latest/version search tests and concurrent identical-upload tests.

5. **Set measurable resource bounds.** Keep version history paged in the UI and compute latest ACTIVE on the server. Limit reference rows to the decided maximum, bound subqueries and response bytes, and synchronize metric registration. Configure real TDB2 access structures or remove the index claims.

6. **Complete security operations.** Add the required threat model, security-event logs, alert metrics, central structured logging, correlation in proxy and store logs, gateway failure limiting, restricted origins, and startup failure for missing outgoing credentials. Production configuration needs TLS, mTLS where applicable, and encryption at rest.

7. **Make recovery and load claims testable.** Use a consistent Fuseki snapshot, verify backup checksums, restore into a new dataset, count triples before replacement, and test two backends and graceful shutdown. Run the D99 load with per-operation p50, p95, p99, throughput, and error rate. Add axe, mutation testing, and a numeric complexity limit.

8. **Make the rules technology-aware.** Add RDF-specific PDM guidance for named graphs, SHACL, identifiers, and indexes. Clarify when standardized business names make API-50 and API-54 not applicable, and when pull-only designs make event rules not applicable.
