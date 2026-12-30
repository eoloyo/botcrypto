# Reuse

One row per capability the component needs: what was reused (product, framework,
protocol or pattern, with version) or why it was built here. Catalogue references
are to input/reuse-catalogue.yaml. Rule references are to input/rules.json
(REUSE-01 to REUSE-09).

## Capabilities

| Capability | Reused | Version | Note |
|---|---|---|---|
| Identity provider (E1) | Keycloak, realm `simpl` and `simpl-other`, clients and users of decision E1, imported at startup | 26.8.4 (quay.io/keycloak/keycloak) | Catalogue: identity-provider. Runs locally in a container as the catalogue allows |
| Token validation | Nimbus JOSE + JWT (own key fetch timing around the JWK source, D108) | 10.9.1 | D94 names Nimbus JWKSourceBuilder; the Spring Security resource server is not used because the decided check order (D51, D162) is implemented in the service's own filter |
| RDF store (E3) | Apache Jena Fuseki, dataset `vocabulary`, TDB2 | 6.4.0, own image `vm-factory-run14-msds1/fuseki:1.0.0` on the pinned `secoresearch/fuseki:6.4.0` base with its unused Silk integration jar removed (owner decision of 2026-12-29, recorded in DEVIATIONS.md, proof in SECURITY-SCAN.md section 3.4) | Catalogue: rdf-store |
| SPARQL building | Jena ParameterizedSparqlString for every query and update; values only as parameters (D94) | 6.3.0 | No hand-built SPARQL; see the performance note below |
| RDF parsing and validation of uploads | Jena RIOT (Turtle parser) | 6.3.0 | REUSE-02: no own Turtle parser |
| HTTP server | Spring Boot embedded Tomcat | Spring Boot 4.1.2 | Framework of the stack (build profile) |
| Web framework | Spring Boot WebMVC | 4.1.2 | Framework of the stack |
| Resilience (circuit breaker for store and key calls) | resilience4j | 2.4.0 | Reused library, not own breaker logic |
| Metrics | Micrometer with the Prometheus registry, `/actuator/prometheus` on the management port (D86) | via Spring Boot 4.1.2 | Counters registered at 0 for every operation at startup |
| Structured logs | logstash-logback-encoder, JSON lines with the record's members as fields (D96) | 8.1 | D105: the Simpl LogWrapper is not in the build input (DEVIATIONS.md) |
| Trace context | Own filter with MDC (D86 behavior) | - | D94 names Micrometer Tracing; it is not part of the build input stack and no tracing backend is part of the build, so the decided behavior is implemented directly. Recorded in DEVIATIONS.md |
| UI framework (E6, D167) | Vue 3 + Vite + TypeScript, PrimeVue in unstyled mode, TailwindCSS from npm | vue 3.5.48, vite 6.4.6, primevue 4.5.5, tailwindcss 3.4.19 | Catalogue: ui-components. The participant-fe-components library itself is not available to the factory, so the views are built on its stack (D167) |
| UI login | keycloak-js with PKCE | 26.2.5 | Reused library, not an own OAuth client (REUSE-01) |
| UI tests | Vitest + @vue/test-utils, ESLint, Prettier in the UI build (D95) | vitest 3.2.7, eslint 9.39.5, prettier 3.10.3 | - |
| Turtle syntax check in the browser | n3 | 1.26.0 | Reused parser, not an own parser (REUSE-02) |
| Secrets | Environment variables in `.env`, created by stack.sh (D131) | - | Catalogue: secrets-and-keys names OpenBao for production; the local stack uses environment files as E4 decides. `.env` is never committed |
| API gateway authorisation | Not used locally; the build checks tokens itself (E6, D17) | - | Catalogue: api-gateway-authorisation is the Tier 1 gateway in production |
| Relational store, messaging, object storage, graph index, certificate authority | Not needed by this component | - | The component has no relational data, no events (pull only, D45), no object storage and no Tier 2 certificates |

## Named patterns used (REUSE-06)

| Pattern | Where |
|---|---|
| Circuit breaker | resilience4j breakers around the store calls and the realm key fetch (ResilienceConfig, FusekiClient, RealmKeyProvider) |
| Retry with bounded backoff | Store reads retry with fixed backoff (D82, D157); writes are never retried blindly but re-checked through the conditional update (D44, D82) |
| Conditional write (compare-and-set through the store) | Every write is one conditional SPARQL update guarded on the state read, with a per-request receipt (D82, D176); VocabularyRepository |
| Default deny | The request pipeline allows nothing unless a rule allows it (D84); RequestPipelineFilter, OperationTable |
| Health endpoint with bounded dependency call | `/v1/health` asks the store once with a 2 s bound (D134); HealthController, VocabularyRepository.storeAnswers |
| Upload slots (semaphore) | At most 4 concurrent creates per instance (D92); UploadSlots |
| Chunked large values | File content stored as index-prefixed chunks because one huge literal is slow in the store (BUILD-LOG.md); VocabularyRepository |
| Graceful shutdown | Spring lifecycle timeout 20 s, compose stop_grace_period; application.yaml, compose.yaml |
| Problem+json everywhere | Own ProblemWriter and a Tomcat ErrorReportValve so even server rejections are problem+json (D158); error package, WebConfig |

## Performance note on D94

D94 requires SPARQL to be built with Jena, never by joining strings with
values. The build follows this: every value goes in as a ParameterizedSparqlString
parameter. The chunk size of the stored content (256 KB) was chosen so that the
per-parameter render cost of ParameterizedSparqlString (one full-text pass per
parameter, measured) stays within the D71 time budget at the 5 MB limit. No
value is ever concatenated into a query as raw text.
