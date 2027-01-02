# Threat model

Short threat model per D186: STRIDE per operation group, at most two pages, with
the mitigation or the decision behind each threat. The alert path is the
platform's (D185); the metrics an alert would use are named at the end (D86).

## Operation groups

1. Reads (list, details, versions, downloads, searches, health, contract document)
2. Writes (create, new version, status changes, external register and delete)
3. Identity (token validation, realm key fetch)
4. Store access (SPARQL queries and updates)
5. UI (browser SPA behind the UI nginx)

## Threats

| Group | STRIDE | Threat | Mitigation or decision |
|---|---|---|---|
| 1 Reads | Spoofing | A caller pretends to be a Governance Authority user | Token validated on every call: signature against the realm keys, issuer, audience, expiry (D17); wrong issuer or audience 401 (E7) |
| 1 Reads | Tampering | A caller alters path or query values to read other data | Path and query values are validated against the decided patterns (D21, D37, D49); unknown parameters rejected; the store is only reached through parameterized SPARQL (D94), so no injection into queries |
| 1 Reads | Repudiation | A user denies a read | Every log line carries traceId, correlationId, userId, operation and status (D86, D96) |
| 1 Reads | Information disclosure | Downloads or lists leak data to unauthorized callers | Role check on every operation (D16, D17); viewer role may read, no role gets 403; health and the contract document are public by decision |
| 1 Reads | Denial of service | Very large or many requests exhaust the service | Body limits (1 MB JSON, 6 MB multipart, D76, D150), head limits with 414/431 (D158, D178), paged lists with pageSize at most 100 (D22), bounded store queries with LIMIT (D85), circuit breaker on the store (D44) |
| 1 Reads | Elevation of privilege | A viewer uses write operations | Write operations require the admin role; 403 otherwise (D17); the UI hides write controls for non-admins (D18) |
| 2 Writes | Spoofing | A forged token authorizes a write | Same token validation as reads; the admin role is required (D17) |
| 2 Writes | Tampering | A malicious Turtle file executes or corrupts something | The file is parsed as data, never executed; RIOT parser (REUSE-02); validation S1 to S7 before anything is stored (D9); content stored as base64 chunks, served byte-identical (D29) |
| 2 Writes | Tampering | Concurrent writes corrupt each other | Conditional store updates guarded on the state read, one transaction per write, receipts (D82, D176); nothing is stored on a 4xx or 5xx (D8) |
| 2 Writes | Repudiation | A user denies a change | `createdBy` from the token email on every vocabulary and version (D27); receipts record which request wrote (D176); JSON logs with userId (D96) |
| 2 Writes | Denial of service | Upload floods | At most 4 concurrent uploads per instance, a fifth gets 503 with Retry-After (D92); file and request size limits (D15, D76) |
| 2 Writes | Elevation | A viewer escalates via the UI | The UI hides write controls without the admin role and the API enforces the role anyway (D17, D18) |
| 3 Identity | Spoofing | A forged or replayed token | Signature, issuer, audience, expiry checked on every call; keys fetched over HTTPS from the realm with cooldown and single-flight (D88, D108, D129, D174); short-lived tokens (E8) expire |
| 3 Identity | Information disclosure | Realm keys or secrets leak | Keys are public JWKS by design; store and Keycloak passwords live in `.env` (never committed, D131) and in the container-only shiro.ini (mode 640) |
| 3 Identity | Denial of service | Keycloak down blocks all calls | Key fetch has a timeout, cooldown and single-flight; failure maps to 503 (D44, D174); the circuit breaker opens (D86) |
| 4 Store | Tampering | SPARQL injection through values | All values are parameters of ParameterizedSparqlString (D94); no value is concatenated as raw text |
| 4 Store | Information disclosure | The store is reachable from outside | Internal compose network only, no host port (D83); Shiro auth with three users and role mappings; compaction open to authenticated store users is accepted (D193, DEVIATIONS.md) |
| 4 Store | Denial of service | Store down or slow | Bounded health call (D134), read timeout with retries (D82), update budget 45 s (D71), circuit breaker, 503 with Retry-After (D44); the store-down backend on 8199 proves the behavior |
| 5 UI | Spoofing | Login CSRF or token theft | keycloak-js with PKCE S256 (E1); tokens stay in memory; CSP without unsafe-inline (D123) |
| 5 UI | Tampering | XSS through vocabulary names or error texts | Vue escapes by default; CSP `script-src 'self'` without unsafe-inline (D123); no inline styles either |
| 5 UI | Information disclosure | Tokens leak to third parties | `connect-src` limited to self and the identity provider (D123); no third-party scripts |
| 5 UI | Denial of service | Clickjacking | `frame-ancestors 'none'` (D123) |

## Metrics an alert would use (D86, D185)

- `vm_api_requests_total{operation, ...}` and `vm_api_errors_total{operation, status}`:
  error rate per operation.
- `vm_api_duration_seconds_*` per operation: latency against the Q1 budgets.
- `vm_circuitbreaker_state{name="store"|"keys"}`: dependency down.
- `vm_upload_slots_available`: upload pressure (D92).
- Backend health `/actuator/health` and the public `/v1/health` (DEGRADED when
  the store does not answer, D134).
