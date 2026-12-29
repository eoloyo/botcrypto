# Reuse (REUSE-07) and patterns (REUSE-06)

## Capabilities

| Capability | Reused | Version | Note |
| --- | --- | --- | --- |
| Identity provider | Keycloak (OpenID Connect) | 26.8.4 | From the reuse catalogue (E1, E6). Realm, clients and users imported at startup. |
| Token validation | nimbus-jose-jwt | 10.11.1 | Library named by D94/D108; no own OAuth client or JWT parser (REUSE-01). |
| RDF store | Apache Jena Fuseki | 6.4.0 | From the reuse catalogue (E3, E6). Dataset `vocabulary`. |
| RDF parsing and SPARQL building | Apache Jena (RIOT, ARQ ParameterizedSparqlString) | 6.4.0 | Standard format parser and query builder reused, not written by hand (REUSE-02, D94). |
| Backend framework | Spring Boot (web, actuator) | 4.1.4 | The stack of the build profile. Routing, dependency injection, management endpoints. |
| HTTP transport to the store | JDK HttpClient | Java 21 | Standard client; the simpl-http-client of the catalogue targets the Simpl TLS profile of production, not this local HTTP stack (see DEVIATIONS.md). |
| Metrics | Micrometer with the Prometheus registry | managed by Spring Boot 4.1.4 | Counters registered at 0 at startup (D86). |
| UI framework | Vue 3 + Vite + TypeScript | vue 3.5.13, vite 6.0.7 | The stack of the build profile (E6, D167). |
| UI components | PrimeVue in unstyled mode | 4.5.1 | Named by the build profile; used unstyled as decided (D167, D185). |
| UI styling | TailwindCSS | 4.1.4 | Named by the build profile. |
| Browser Turtle parser | N3 | 1.17.4 | Standard parser for the D13 browser syntax check; not written by hand (REUSE-02). |
| Reverse proxy | nginx | 1.31.11-alpine | Serves the UI, proxies the API, answers the server-level rejections (D122, D178). |
| Problem format | RFC 9457 problem details with Belgif and Simpl problem types | n/a | Standard format reused (D48); no own error format. |
| Licence | EUPL 1.2 | n/a | Named by the published contract and D97; LICENSE file included. |

## Built ourselves, and why

- `CircuitBreaker` (store package): a small breaker around the store calls (D103).
  Resilience4j is not in the technology stack of this build and adding a library needs a
  decision; the decided behaviour (open after repeated failures, half-open probe, closed
  again) is small. Recorded in DEVIATIONS.md.
- `RequestSupport`: hand parsing of the incoming request. This is not a standard format
  parser: the decided order of checks and the exact issue names (D51, D52, D70, D121,
  D169, D195) require reading parts, parameters and the raw query string in a specific
  order that a framework binder does not give.
- The UI screens: no component library screen exists for this component; PrimeVue
  unstyled plus Tailwind is the decided way (D167).

## Patterns used (REUSE-06)

| Pattern | Where |
| --- | --- |
| Microservices, one service per component | the whole build (MACH) |
| Stateless service, state in the store | backend holds no session state; tokens are validated per request |
| Least privilege | role table per operation (D16, D84); store read and update users (D83); keycloak on 127.0.0.1 (D98) |
| Defence in depth | token check in the service itself plus the gateway in production (D17); proxy rejections plus service validation (D122) |
| Circuit breaker | `store/CircuitBreaker` around the Fuseki calls (D103, D134) |
| Retry with backoff | read retries in `FusekiStoreGateway` (D44); conditional write retries in `VocabularyService` (D82, D157) |
| Graceful degradation | 503 with Retry-After when the store is down (D44); health DEGRADED (D134) |
| Conditional writes (compare and set) | SPARQL updates guarded by expected version, status and requestId (D82) |
| API first, contract served | `/v1/openapi.yaml` served from the service (D79) |
| Twelve-factor config | all variation through environment variables (`AppProperties`, `.env`, D131) |
