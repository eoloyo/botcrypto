# Architecture overview

## Components

- **Proxy and UI**: nginx serves the built Vue bundle on port 4433 and proxies
  `/v1` to the backend on port 8080. It publishes host ports 4433 and 8196.
  It never forwards `/actuator`; that path returns a 404 problem document
  (D120, D190).
- **Backend**: stateless Spring Boot 4.1.3 application on Java 21. It validates
  the bearer token and roles itself, validates Turtle content, applies the API
  contract and translates requests to SPARQL over HTTP (D17).
- **Store**: Apache Jena Fuseki 6.4.0 with dataset `vocabulary` on TDB2 in the
  compose volume `fuseki-data`. It is reachable only on the internal network
  (D83, D107). Data lives in four named graphs (see `docs/logical-data-model.md`).
- **Identity provider**: Keycloak 26.8.4 with realm `simpl` imported at start,
  including clients and the three test users (E1).

Networks: `edge` carries the proxy, backend and Keycloak; `internal` carries
the backend and store. The store has no route from the edge network.

## Request flow

1. A request reaches nginx. nginx applies request line and header buffer
   limits, answers malformed requests and TRACE with problem documents, and
   proxies `/v1` to the backend.
2. `ApiFilter` runs before Spring MVC and applies checks in a fixed order:
   management port bypass, URI length (414), header size (431), method and
   TRACE (405 with Allow when the path is declared), path firewall (400),
   path match, token and role (401, 403), Accept (406), Content-Type (415),
   Content-Length (413), upload slot limit (503), then Spring MVC.
3. Spring controllers delegate to `VocabularyService`,
   `ExternalVocabularyService` or `HealthService`.
4. Services parse multipart or JSON, run field checks, Turtle syntax and
   semantic validation, reference checks, build SPARQL updates and call the
   store through `VocabularyStore` and `StoreClient`.
5. `ProblemAdvice`, `ProblemWriter` and `ApiErrorController` turn every error
   into the decided `application/problem+json` body.

## Concurrency and scaling

Writes to one vocabulary are serialised in the store with conditional SPARQL
`DELETE/INSERT WHERE` updates that check the latest version number or status
and replace `vm:lastChangeId` (D82). A losing writer re-reads and retries with
50, 100, 200, 400 and 800 ms backoff and up to 50 percent jitter inside the
D71 budget (D157). No in-process lock state exists, so two or more backend
instances can share one store (D102). The compose service has no container
name and no host port, so `docker compose -p vm-factory-run14-msds1 -f
compose.yaml up -d --scale backend=2 --wait` runs two instances behind the
proxy (D102). `stack.sh up` starts the default single instance. Requests that create
or replace content use a per-instance semaphore of four slots; a fifth gets
503 with `Retry-After: 5` (D92).

## Resilience

- Store connect timeout 2 s, read response timeout 10 s, update timeout 45 s.
  Read queries are retried at most twice after 200 ms and 400 ms on a
  connection failure or timeout. Updates are not retried by the service
  (D44, D71).
- Resilience4j circuit breakers wrap store calls and realm key fetches. A
  breaker opens after at least 10 calls in a 20-call window with at least 50
  percent failures, stays open 10 s, then lets 3 probes through (D103).
- Realm keys are cached. One fetch runs at a time with a 10 s cooldown after
  a failure. Unknown key ids fail closed with 503 while the identity provider
  is unavailable (D44, D88, D174).
- `/v1/health` returns 200 UP, 200 DEGRADED when the store answers but no
  realm keys are cached and Keycloak is unreachable, or 503 DOWN when the
  store does not answer within 2 s (D44, D134).

## Observability

Structured JSON logs (logstash format) carry `traceparent`, `X-Correlation-Id`
and the operation path. `ObservabilityFilter` creates the correlation id and
trace context when absent and returns `X-Correlation-Id`. Micrometer counters
and timers are registered for every operation at 0 on start and exposed in
Prometheus format on the management port at `/actuator/prometheus` (D86).
The management port is not published to the host and is not forwarded by the
proxy (D120, D190).

## Limits and resource controls

- Upload limit 5 242 880 bytes per `vocabularyFile` part and 6 291 456 bytes
  per multipart request. JSON bodies at most 1 048 576 bytes. At most 64
  multipart parts. Page size 1 to 100. Search arrays 1 to 100 items. At most
  20 aliases per external vocabulary. Vocabulary names 3 to 64 characters.
  Descriptions and changelogs 1 to 1000 characters after trimming (D15, D22,
  D37, D38, D56, D76, D110).
- Container CPU and memory limits are set in `compose.yaml` with D202 defaults:
  backend 2 CPU and 1.5 GB, store 2 CPU and 2 GB, Keycloak 1 CPU and 1 GB,
  proxy 0.5 CPU and 256 MB. JVM heap is 75 percent of the backend limit with
  `MaxRAMPercentage`.
- Graceful shutdown is enabled (`server.shutdown: graceful`, 20 s timeout);
  compose sets `stop_grace_period: 25s` for the backend and 30 s for the store.
  Containers run as non-root users where the image allows it.
