# Runtime errors (step 70)

What the services logged during api, ui, fuzz: 86383 log lines read. An observed check: it never decides. An error here can be one that a test causes on purpose, or one that a fallback hides while the test passes; step 70b says which. Values in the messages are taken out.

## Errors (1)

| Service | Kind | Times | During | Message |
|---|---|---|---|---|
| backend | error | 70 | fuzz 70 | ProblemAdvice: Unexpected failure: MultipartException |

## Warnings seen 100 times or more in one window (1)

| Service | Kind | Times | During | Message |
|---|---|---|---|---|
| keycloak | warning | 262 | api 262 | [org.keycloak.protocol.oidc.endpoints.TokenEndpoint.full-scope-allowed] (executor-thread-<n>) Client <value> in the realm <value> has <value> switch enabled. This client switch is deprecated and will  |

## Stub services (about the tests, not the build)

None.
