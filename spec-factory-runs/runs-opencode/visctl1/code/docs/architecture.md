# Architecture overview

## Shape

One backend service (Spring Boot 4.1.4, Java 21) behind an nginx proxy, with Apache Jena
Fuseki as the RDF store and Keycloak as the identity provider. The UI is a Vue 3 single
page application built with Vite, served by the same nginx that proxies the API, so the
browser sees one origin (MACH-04: the UI uses the public API like any other client).

```
browser --> nginx :4433 (UI static, /v1, /actuator) --+--> backend :8080 (API /v1)
                :8196 (API only)                     |       management :9090 (actuator, metrics)
                                                     +--> fuseki :3030 (dataset vocabulary, internal network only)
browser --> keycloak :8193 (127.0.0.1 only)  --> token issue, JWKS
```

## Backend layers

- `web`: the controllers. Spring MVC is used only for routing; every request is parsed
  by hand (`RequestSupport`) so the decided order of checks (D51, D162, D206) and the
  exact problem answers (D48, D55, D66) hold for odd input too. `AuthFilter` (a servlet
  filter) does authentication and role checks before any controller runs (D17, D84).
- `security`: JWT validation with nimbus-jose-jwt against the Keycloak JWKS (D108,
  D132), the operation role table (D16, D84) and the auth context (D27 creator).
- `domain`: `VocabularyService` and `ExternalVocabularyService`: the use cases,
  conditional writes with retries (D82, D157), the identical-version check (D46, D194).
- `validation`: Turtle syntax (Jena RIOT), the semantic rules S1 to S7 and the
  reference check with its warnings (D9 to D12, D47). The reference check is one store
  query per upload (Q5, NFR-05).
- `store`: `StoreClient` builds every SPARQL query and update with Jena
  ParameterizedSparqlString (D94); filtering, sorting and paging run in the store
  (D85). `FusekiStoreGateway` is the HTTP transport with timeouts, read retries, basic
  auth and a circuit breaker (D44, D103). `CircuitBreaker` is our own small breaker
  (see DEVIATIONS.md for why not Resilience4j).
- `problem`: the Belgif and Simpl problem types and their texts (D48, D55, D66, D197).
- `metrics`: Micrometer counters registered at 0 at startup for every decided label
  (D86), Prometheus on the management port.

## Data model

The store holds two named graphs (D87): `.../graph/internal` for the vocabularies and
their versions, `.../graph/external` for the registered external vocabularies. The
metadata is denormalized RDF; the content of each version is one literal in the internal
graph (D106). Resource IRIs come from `Sparql` (`.../id/vocabulary/<Name>` etc.). See
`docs/ldm.md` for the logical model traced to the CDM.

## Security

- Every operation has an explicit role rule; a request that matches no declared
  operation never reaches a handler (D84). No token gives 401, a token without the role
  gives 403, an unknown path with a token gives 404 (D67).
- The service validates the token itself: signature against the Keycloak JWKS, issuer,
  audience `vocabulary-manager-be`, expiry (D17, E5, D132).
- The store is not published on a host port (D107) and requires basic auth (D83); the
  Keycloak port is bound to 127.0.0.1 (D98).
- The proxy answers the rejections the HTTP server raises (D122, D158, D178) and sets a
  Content-Security-Policy on the UI (D123).
- THREATS.md holds the threat model (D186).

## Operations

- One command starts the stack (`stack.sh up`, D131) with health checks on every
  service; the backend liveness probe is on the management port so the backend stays up
  while the store is down (D152).
- Graceful shutdown: Spring Boot stops accepting work and the store pool drains.
- Container CPU and memory limits are set in `compose.yaml` (D202).
- Backup and restore: `scripts/backup.sh` and `scripts/restore.sh` (Q3); the round trip
  is tested on this build (see QUALITY.md).
- No scheduled jobs exist in this component, so the backlog and lock rules do not apply.
