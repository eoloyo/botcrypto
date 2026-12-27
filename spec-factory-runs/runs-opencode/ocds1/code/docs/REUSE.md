# Reuse and build decisions

## Products reused

| Capability | Product reused | Notes |
|---|---|---|
| RDF store | Apache Jena Fuseki 6.2.0, TDB2 dataset `vocabulary` | E3; named graphs, SPARQL 1.1 query/update, online compact |
| RDF parsing / queries | Apache Jena ARQ / RIOT 6.2.0 | D94; parameterised queries/updates via `ParameterizedSparqlString` |
| Identity provider | Keycloak 26.8.3, realms `simpl` and `simpl-other` | E1/E7/E8; OIDC password grant for tests, public PKCE UI client |
| Java runtime / framework | Eclipse Temurin 21 JRE, Spring Boot 4.1.3 (Spring MVC, Actuator, Micrometer) | Backend application |
| JWT verification | Nimbus JOSE+JWT 10.11 (`JWKSet`, `JWSVerifier`) | Chosen for D88/D108 timing and cooldown rules |
| Circuit breaker | Resilience4j 2.4.0 | D103; metrics exposed via Micrometer |
| Logging | Logback + Logstash encoder | D96 JSON lines; no personal data in logs |
| UI framework | Vue 3, Vite 6, TypeScript 5, Vue Router 4 | Build profile |
| UI components / styling | PrimeVue 4 (unstyled), Tailwind CSS 3 | D167 |
| Turtle check in browser | N3.js | D13; server Jena check remains authoritative |
| Web server / proxy | nginx 1.31.11 (binary and mime.types copied into a scratch own image) | Static UI, API proxy, CSP, proxy limits |
| Quality tooling | JUnit 5, Mockito, Vitest, Playwright, Jena SHACL, JaCoCo, Spotless, ESLint, Prettier, Trivy | Build and verify tooling |

## Own components over ~100 lines (D93)

| Component | Possible reuse | Why own code was used |
|---|---|---|
| `PreDispatchFilter` | Spring Security filter chain / gateway | Needs D67/D126/D139/D158/D172 ordering across known paths, unknown methods, TRACE/HEAD/OPTIONS, token, media negotiation, size and upload slot before controllers; Spring Security's default ordering and error bodies did not match the decisions. |
| `Operations` | OpenAPI-generated router | Single explicit operation/role/media table keeps 401/403/405/406/415 order visible and auditable; generated stubs did not model the decided status order. |
| `QuerySupport`, `RequestSupport` | Spring MVC binding + Bean Validation | Need strict UTF-8 percent decoding, repeated/unknown query parameter issues, D49/D21/D22/D37/D73/D130 date and URI validation and paging links (D78/D111). |
| `FormSupport`, `MultipartSupport` | Spring multipart binding | D169/D51/D52/D70/D195 need custom part-count, size-before-shape, duplicate/unknown/empty-name part handling and 6 MB/5 MB distinctions that servlet limits alone did not express. |
| `TurtleParser`, `ValidationService` | Jena RIOT parser only | Jena is reused for parsing and models; the own layer implements syntax error location, S1-S7 semantics, raw prefix locations (D171), blank-node locations (D199), duplicate labels, reference lookup and bounded warnings (D10/D11/D12). |
| `TurtleParser.extractRawPrefixes`, `extractBlankNodeLabels` | Jena parser labels | Jena renames blank nodes and resolves relative prefixes; the source-text pass preserves declared namespaces/labels required by D171/D199. |
| `TokenAuthenticator`, `KeyManager` | Spring Security resource server / Nimbus JWKSourceBuilder | D88/D108/D129 require exact key cache, single-flight first fetch, 10 s cooldown, 2 s timeout and fail-closed 503 behavior; Nimbus JWKSet/JWSVerifier is reused inside it. |
| `StoreClient`, `InternalRepository`, `ExternalRepository`, `ReferenceRepository` | Jena SPARQL builders/HTTP client | D82/D85/D94 conditional updates, receipts, union searches, bounded queries and one-query reference check required explicit SPARQL; Jena `ParameterizedSparqlString` is used. |
| `ProblemException`, `ProblemHandler`, `ProblemWriter`, `ProblemErrorReportValve` | Spring problem details support | D48/D55/D104 need one exception model and exact problem+json for filter, controller and Tomcat connector-level errors (D158). |
| `JsonSupport` | Jackson | Small strict JSON reader/writer for request shape and unknown fields (D52/D68/D182). |
| `MetricsRecorder`, `TraceContextFactory` | Micrometer tracing | Adds operation-count/error/duration with bounded labels and W3C trace/correlation forwarding (D86). |
| `nginx.conf` | nginx default proxy config | D122/D155/D178 need proxy body limit 7 MB, problem+json proxy errors, TRACE Allow mapping, `/actuator` suppression, SPA route whitelist and two-backend DNS resolution. |
| `auth.ts` | Keycloak JS adapter | Browser PKCE flow without extra runtime package; stores access/refresh tokens in sessionStorage and exchanges code at Keycloak token endpoint. |

## Deviations

- D105: the Simpl LogWrapper and log shipping library are not in the build input; JSON lines via Logback are used instead (CODE-21, CODE-52, SEC-11).
- D108 overrides D94 for realm keys: Nimbus `JWKSet`/`JWSVerifier` with own fetch timing instead of Spring's key source builder.
- D48 records the API-46 problem-type deviation (belgif types for 400/404/500/503; simpl types for 401/403/409/413/415).
- D193 overrides D83 for compaction: Fuseki 6.2.0 cannot limit `/$/compact` to a single admin user, so read/update users may also start it; store has no host port and is internal-network only.
