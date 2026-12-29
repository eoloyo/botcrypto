# Threat model (D186)

STRIDE per operation group, at most two pages. The alert path is the platform's (D185);
the metrics an alert would use are named per threat (D86).

## Actors and assets

Assets: the vocabulary content and metadata in the Fuseki store, the token validation
keys (Keycloak JWKS), the availability of the API. Actors: the Governance Authority
users (admin, viewer), anonymous callers, consuming services, the platform operator.

## Spoofing

| Threat | Mitigation or decision |
| --- | --- |
| A caller forges a token | The service validates the JWT signature against the Keycloak JWKS itself (D17, D108), checks issuer, audience `vocabulary-manager-be` and expiry (E5, D132). Metric: `vm.auth.failures`. |
| A token from another realm or client is reused | Wrong issuer gives 401 (E7); a client without the audience mapper gives 401 (E7); an expired token gives 401 (E8). |
| A caller pretends to be another creator | The creator is taken from the token claims, never from the request (D27, D165). |

## Tampering

| Threat | Mitigation or decision |
| --- | --- |
| Concurrent writes corrupt a vocabulary | Conditional SPARQL updates guarded by the expected latest version, status and a requestId marker, with read-back verification and retries (D43, D82, D157). Metric: `vm.write.conflicts`. |
| A retry of a write applies twice | The requestId marker makes a retried conditional update a no-op when it already ran (D82, D171, D176). |
| Uploads overwhelm the service | 5 MB file limit, 6 MB request limit, 64 parts limit (D15, D76, D169), 4 concurrent upload slots (D92, D170). Metric: `vm.uploads.rejected`. |

## Repudiation

| Threat | Mitigation or decision |
| --- | --- |
| An admin denies a status change | Every write stores the creator and the request id (D27); structured logs carry the operation, the name and the correlation id (D86, D96, D105). Personal data in logs is limited to what D80 and D173 allow. |

## Information disclosure

| Threat | Mitigation or decision |
| --- | --- |
| The store is reached from outside | No host port for Fuseki (D107); basic auth on every store call (D83); internal compose network only. |
| Error answers leak internals | Problem answers carry decided texts only (D48, D55, D66, D197); a 500 gives the generic text (D60, D179). |
| Tokens leak in logs | The authorization header is never logged (D80, D173). |
| The UI loads foreign content | Content-Security-Policy on the UI server (D123). |

## Denial of service

| Threat | Mitigation or decision |
| --- | --- |
| The store is slow or down | Timeouts (2 s connect, 10 s read, 45 s update), read retries at most 2, circuit breaker that answers 503 at once while open (D44, D103, D134). Metric: `vm.store.failures`, health DEGRADED. |
| The identity provider is slow or down | The JWKS is cached; a failed refetch keeps the old keys and answers 401 for unknown kids (D88, D129, D174). |
| Huge or odd requests | Rejected before routing with 400, 405, 413, 414 (D67, D158, D169, D178); the proxy answers the server-level rejections as problem+json (D122). |
| Backup or restore loses data | Restore loads into a staging copy, checks the triple count and refuses to leave the store emptier (Q3, D89); scripts/backup.sh and scripts/restore.sh. |

## Elevation of privilege

| Threat | Mitigation or decision |
| --- | --- |
| A viewer calls an admin operation | The role table denies it with 403 before any handler runs (D16, D84); the UI hides the actions and shows the decided text on direct URL access (D18). Metric: `vm.authz.failures`. |
| An unknown path reaches a handler | Default deny: no token gives 401, a token gives 404, and no handler without a role rule exists (D84, D67). |
| A store user overreaches | Read and update users are separate (D83); the update user is used only for updates. See DEVIATIONS.md for the shiro limit. |
