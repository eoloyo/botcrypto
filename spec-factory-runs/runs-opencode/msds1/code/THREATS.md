# Threat model

Scope: the Vocabulary Manager backend, UI, proxy and its use of Keycloak and
Fuseki. The platform owns TLS, encryption at rest, alerting and failed-token
limiting (D185). Each row names a STRIDE category, the mitigation in this
build or the decision behind it.

## Authentication and access

| STRIDE | Threat | Mitigation or decision |
|---|---|---|
| S | A caller claims another user or role | JWT signature checked against Keycloak realm keys; roles read only from the verified `realm_access` claim (D17). |
| T | A token is altered in transit or in the client | RS256 signature check, issuer, audience and expiry checks; no unsigned or symmetric algorithms accepted. |
| R | A user denies an action | Structured logs carry the operation, correlation id and traceparent; creator is stored per version and external vocabulary (D27). |
| I | Token contents leak through errors or logs | 401 and 403 details are fixed free text without token content; tokens and passwords are never logged (D197). |
| D | Token verification is bypassed by ordering | Authentication and role checks run before body and field validation; fail closed on any verification error (D17). |
| E | A viewer performs an admin action | Backend checks `GA_VOCABULARY_ADMIN` on every write; the UI hides restricted actions and direct form URLs show the D18 text. |
| E | User without a role reads data | Every secured operation requires one of the two roles; `ga-norole` gets 403 (D16). |
| D | Repeated bad tokens exhaust key fetching | One key fetch runs at a time with a 10 s cooldown and a circuit breaker; failed fetches fail closed (D44, D103, D174). |

## Proxy and network

| STRIDE | Threat | Mitigation or decision |
|---|---|---|
| S | Request smuggling or malformed request line | nginx rejects malformed requests with a 400 problem document; Tomcat and nginx header limits are bounded to return 414 and 431 (D178). |
| T | Bypassing the proxy limits by calling the backend | The backend repeats the URI, header, method, media type and size checks in `ApiFilter`. |
| R | Actuator or metrics are exposed through the proxy | `/actuator` returns 404 through the proxy and the management port is not published on the host (D120, D190). |
| I | Store is reached from outside the stack | Store has no host port and is attached only to the internal network (D83, D107). |
| D | Large or slow request holds a thread | Request and file sizes are bounded; at most 4 upload slots per instance; a fifth gets 503 with Retry-After 5 (D92). |
| E | Cross-site scripting through stored vocabulary text | Vue escapes interpolated values, `v-html` is forbidden by ESLint, and Turtle bytes are served as downloads with text/turtle. |

## Create, version and status changes

| STRIDE | Threat | Mitigation or decision |
|---|---|---|
| S | A viewer submits a create or status change | Write methods require the admin role; role check precedes body parsing (D16, D17). |
| T | A malformed upload corrupts the store | Turtle syntax and semantic rules S1 to S7 run before the conditional write; any failure stores nothing (D8, D9). |
| R | A user denies creating a version | `createdBy` and timestamps are stored on every version and external vocabulary (D27). |
| I | One error report leaks internal state | Validation issues contain only file locations, field names and fixed messages; server stack traces are never returned. |
| D | Concurrent writes lose updates or create duplicate version numbers | Conditional SPARQL updates check the latest version or status and replace a concurrency token; losing writers retry with bounded backoff (D82, D157). |
| D | A 5 MB upload or duplicate retry exhausts memory or time | 5 MB file, 6 MB request, 1 MB JSON and 4 upload slots are enforced; retries stay inside the D71 budget (D71, D92, D110). |
| E | Deprecated reference is silently accepted | Deprecated internal version references produce warnings; missing internal references are S7 errors (D10, D11, D12). |
| E | Status changes have no confirmation in the UI | The D209 modal asks for confirmation, focuses Cancel and sends no request on Cancel or Escape. |

## Read, list, search and download

| STRIDE | Threat | Mitigation or decision |
|---|---|---|
| S | A caller spoofs the read identity | All reads except `/v1/health` require a verified token and a role. |
| T | Query filters change data or inject SPARQL | Request parameters are validated against closed sets and bound with parameterized SPARQL; no string concatenation of user values. |
| R | A user denies reading restricted data | Read operations are logged with correlation id; access requires a role. |
| I | A query dumps the store or times out | Every list query has ORDER BY, LIMIT and OFFSET with pageSize at most 100; search arrays are at most 100 items; count queries are separate (D38, D85). |
| D | Paging over a large store is slow or unstable | Sorting and paging run in the store with bounded LIMIT; ties are broken deterministically (D23, D85, D188). |
| E | A caller enumerates vocabulary names | Names are visible to any authenticated reader by design; error details do not reveal unauthenticated information. |

## Store and dependency failures

| STRIDE | Threat | Mitigation or decision |
|---|---|---|
| S | Store credentials are exposed | Store passwords are generated into `.env` at start and passed by environment; the store is internal only. |
| T | Backend trusts a store error body | Store HTTP errors are mapped to fixed problem bodies; 401 and 403 from the store stay 500 and are logged without the password (D201). |
| R | A failed write leaves a partial change | Each write is one conditional SPARQL update; a failed request stores nothing (D8). |
| I | Store outage leaks internals | A store connection failure, timeout or open breaker returns 503 with the D44 detail and Retry-After 5. |
| D | A store or Keycloak outage makes the service unavailable | Health reports DOWN or DEGRADED; cached realm keys keep token checks working while Keycloak is down; breaker opens fast (D44, D103, D134). |
| E | A user bypasses validation by retrying a failed conditional write | Validation runs once before the conditional write; retries repeat only the condition and write (D92). |

## Operations and platform

| STRIDE | Threat | Mitigation or decision |
|---|---|---|
| S | A backup or compaction task is run by an unauthorised user | Ops scripts require admin credentials; `/actuator` and store ports are internal. D193 records the Fuseki compaction user limitation. |
| T | A corrupted backup is restored over good data | `restore.sh` loads into a new dataset, verifies every graph count, and only then replaces the target; a count mismatch leaves the original untouched (Q3). |
| R | A restore cannot be audited | The restore script prints verified and replaced dataset names; backups carry a SHA-256 file and manifest with graph counts. |
| I | Backup archives leave the host unprotected | Archives are written under the operator UID; `BACKUP_TARGET` is the external encrypted storage configured by operations. |
| D | Compaction runs during peak load | The example weekly schedule runs after the daily backup; compaction is online and non-blocking (D156). |
| E | A failed scheduled round stops recovery | The component has no backlog recovery job. The backup and compaction scripts are one-shot commands with explicit exit codes. |

## Monitoring points

An alert would use the Prometheus series registered at start: operation
request counts, error counts by status and duration, circuit breaker state,
upload slot rejections, store call outcomes, JWT verification failures and
health status (D86, D186). Alert routing belongs to the platform (D185).
