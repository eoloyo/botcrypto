# Threat model

Scope: Vocabulary Manager API, UI, Keycloak, nginx, and Fuseki. The local plain-HTTP deployment is an accepted factory risk under D185. Production TLS, encryption at rest, token-failure limiting, and alerting belong to the platform.

| Operation group | STRIDE threat | Mitigation or decision |
|---|---|---|
| All API operations | Spoofing: a caller reuses or forges a token. | Nimbus verifies issuer, audience, signature, expiry, and not-before. Unknown keys fail closed. Roles are checked after authentication under D17, D88, D132, and D174. |
| All API operations | Tampering: headers, query values, JSON, or multipart fields are altered. | Strict content negotiation, duplicate detection, unknown-field rejection, int32 and URI checks, bounded bodies, and parameterized store calls apply D51, D52, D73, D91, D169, and D206. |
| Reads and searches | Information disclosure: a caller reads without a role or enumerates internal paths. | Default deny requires viewer or admin on every declared operation. Unknown paths never reach a handler. Management and store ports are not published. |
| Creates, versions, and registration | Tampering or elevation: invalid RDF or a viewer write changes state. | Admin role, 5 MB file and 6 MB request limits, four upload slots, syntax and semantic validation, and conditional atomic writes apply D9, D51, D82, D92, and D169. |
| Status changes and deletes | Repudiation: a change cannot be attributed. | createdBy and UTC timestamps are stored. Logs use subject, operation, trace, and correlation IDs, never email or tokens, under D80, D96, and D173. |
| Status changes and deletes | Tampering: concurrent replicas lose an update or duplicate a version. | Conditional store updates, request receipts, bounded retries, and backoff with jitter apply D82, D157, and D176. |
| Downloads and external content | Information disclosure: content or credentials leak through logs, proxies, or error pages. | Role checks protect content. Proxy and store logs exclude authorization data and query text. Problem responses contain no token or secret. |
| All dependencies | Denial of service: Fuseki or Keycloak exhausts request threads. | Timeouts, bounded reads, no update retry, four upload slots, and Resilience4j breakers apply D44, D71, D92, and D103. |
| UI | Spoofing or tampering: script injection, clickjacking, or unauthorized actions. | Vue escaping, no inline script or style, CSP, frame denial, same-origin cookies through Keycloak, hidden write actions, server-side role checks, and keyboard-accessible dialogs apply D18, D123, D209, and D210. |
| Operations | Tampering or information disclosure: backups, restore, or compaction expose the store. | Fuseki has no host port. Admin credentials come from the environment. Restore validates SHA-256 and candidate count before replacement. Backup targets are configurable external storage. |

## Alert path

The platform owns alert delivery under D185 and D186. Useful metrics are `vocabulary_requests_total`, `vocabulary_errors_total` by operation and status, `vocabulary_duration_seconds`, `http_server_requests_seconds`, and `resilience4j_circuitbreaker_state` for `vocabularyStore` and `tokenService`. An alert can use rising 500 or 503 rates, p95 duration, or an open breaker. `smoke.sh` reads Prometheus inside the stack because no management host port is published.
