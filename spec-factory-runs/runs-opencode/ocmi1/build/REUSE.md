# Reuse record

## Catalogue choices

| Capability | Decision |
|---|---|
| Identity provider | Reuse Keycloak 26.8.4 with OpenID Connect, realm roles, and the decided clients and users. |
| API gateway authorisation | Spring Cloud Gateway remains the production Tier 1 control. The local build validates tokens and roles itself under D17 so the rules are testable without a gateway. |
| Secrets and keys | OpenBao is the production target. This factory stack generates local secrets into a mode-600 `.env` and injects them through the environment under D131. |
| Certificate authority | EJBCA is not used because this component has no Tier 2 certificate flow. |
| Relational store | PostgreSQL is not used because the decided aggregate and content model is RDF. |
| Messaging | Kafka is not used because publication and deprecation are pull-only under D45. |
| RDF store | Reuse Apache Jena Fuseki 6.4.0 and TDB2 with separate read, update, and operations-admin users. The own image removes the unused Silk ARQ jar and installs checksum-pinned OS security updates from local packages. |
| Graph index | Neo4j is not used because no federated catalogue index belongs to this component. |
| Object storage | MinIO is not used because content and metadata share one RDF transaction under D106. |
| Dataspace connector | Eclipse EDC is not used because this build has no contract negotiation or data transfer flow. |
| HTTP client | simpl-http-client is not available in the input and no agent-to-agent call is made. Jena RDFConnection and JDK HttpClient call only Fuseki and Keycloak. |
| Participant shared code | participant-common libraries are not present in the build input, so no class is copied or forked. |
| UI components | participant-fe-components is unavailable under D167. The build uses Vue 3.5.42, PrimeVue 4.4.1 in unstyled mode, and TailwindCSS 4.1.17 from npm. |
| Architectural patterns | Reuse anti-corruption adapter, circuit breaker, bulkhead, conditional update, retry with backoff and jitter, cache-aside, transaction, and default-deny patterns. |
| Ticketing | UVdesk is planned and no support-ticket capability belongs to this build. |

## Own infrastructure components

Request validation uses the second option in D93: own Spring MVC and servlet checks plus `OperationsContractTest`, which compares every operation, parameter, limit, and pattern with `docs/openapi-decided.yaml`. A maintained OpenAPI validator was not added because the decided multipart, problem, routing, and check-order rules need explicit code. The published contract remains the comparison source.

| Component | Reused product or library | Reason for the remaining own code |
|---|---|---|
| `ValidationService` | Jena RIOT and ARQ parsers | Jena supplies Turtle parsing. Own code implements only decided rules S1 to S7, exact locations, and warning policy; no Simpl validation library is in the input. |
| `VocabularyStore` | Jena `ParameterizedSparqlString`, `RDFConnection`, and TDB2 | D94 requires parameterized Jena queries. Own code defines the RDF mapping and conditional transactions. |
| `StoreHttpClient` | JDK `HttpClient` | Supplies preemptive Basic authentication and bounded plumbing to Jena. The delegate JDK authenticator removed the manual header before the first request. simpl-http-client is unavailable and no external agent call exists. |
| Store image | Secoresearch Fuseki 6.4.0 and Alpine packages | Removes the unused Silk ARQ dependency and applies checksum-pinned BusyBox, OpenSSL, and SQLite fixes. The build uses no network. |
| Operations scripts | Fuseki backup and compaction tasks, Jena `tdbloader` and `tdbquery` | Adds checksum manifests, isolated candidate restores, exact quad counts, receipt cleanup, and rollback. Candidate validation uses a separate JVM so it does not exhaust the live store heap. |
| `TokenService` | Nimbus JWKSet, JWSVerifier, and DefaultJWTClaimsVerifier | D108 and D132 require Nimbus with own 10-second fetch timing and single-flight behavior. Signature and claim checks are not own cryptography. |
| `ApiFilter` and `Operations` | Spring MVC and servlet filters | The operation table applies D84 default deny and D206 routing consistency. `OperationsContractTest` checks it against Spring MVC, the proxy map, and OpenAPI. |
| `StrictRequestWrapper` | Servlet request and multipart APIs | Adds strict repeated-field and size checks. It does not parse multipart itself, as required by D121. |
| `Pagination` | JDK URI and Spring MVC utilities | Builds the decided page links and preserves request parameters. No general pagination product fits this wire contract. |
| `Problems` and `ApiExceptionHandler` | Spring MVC exception handling | D104 requires one own exception base and one handler because no shared Simpl exception library is used. |
| `ProblemErrorReportValve` | Tomcat `ErrorReportValve` extension point | Converts container-level refusals to problem JSON under D158 without replacing Boot's web server factory. |
| UI file check | N3 1.26.0 | N3 parses Turtle in the browser. Own code applies only the decided size limit and message mapping. The server remains authoritative under D200. |

All framework behavior is extended through configuration or extension points. No framework source is vendored or patched. Dependency and image versions are pinned. The SBOM and `SECURITY-SCAN.md` record vulnerability and licence evidence.
