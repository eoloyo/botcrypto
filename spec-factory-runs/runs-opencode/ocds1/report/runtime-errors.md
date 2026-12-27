# Runtime errors (step 70)

What the services logged during api, ui, fuzz: 13501 log lines read. An observed check: it never decides. An error here can be one that a test causes on purpose, or one that a fallback hides while the test passes; step 70b says which. Values in the messages are taken out.

## Errors (9)

| Service | Kind | Times | During | Message |
|---|---|---|---|---|
| backend | error | 1 | fuzz 1 | PreDispatchFilter: Unexpected request failure for DELETE /v1/external-vocabularies/Vm02b8cb811093E1 |
| backend | error | 1 | fuzz 1 | PreDispatchFilter: Unexpected request failure for GET /v1/content/A00 |
| backend | error | 1 | fuzz 1 | PreDispatchFilter: Unexpected request failure for GET /v1/external-vocabularies/DublinCoreTerms/content |
| backend | error | 1 | fuzz 1 | PreDispatchFilter: Unexpected request failure for GET /v1/external-vocabularies/Vm016929af7003E |
| backend | error | 1 | fuzz 1 | PreDispatchFilter: Unexpected request failure for GET /v1/health |
| backend | error | 1 | fuzz 1 | PreDispatchFilter: Unexpected request failure for GET /v1/vocabularies/HealthcareVocabulary |
| backend | error | 1 | fuzz 1 | PreDispatchFilter: Unexpected request failure for PATCH /v1/vocabularies/HealthcareVocabulary |
| backend | error | 1 | fuzz 1 | PreDispatchFilter: Unexpected request failure for POST /v1/external-vocabularies/content |
| backend | error | 1 | fuzz 1 | PreDispatchFilter: Unexpected request failure for POST /v1/external-vocabulary/searches |

## Warnings seen 100 times or more in one window (0)

None.

## Stub services (about the tests, not the build)

None.
