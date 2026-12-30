# API fuzzing (step 70)

Schemathesis against `http://localhost:8196/v1`, contract `specs/api/vocabulary_openapi-tier1.yaml`, 30 examples per operation, seed 1. Known failures from `fuzz-known.yaml` are explained by a decision; the rest are findings.

Operations: 20. Failed checks: 27. Explained by a decision: 4. Findings: 23. Server errors: 0.

## Findings

| Operation | Check | Status | Server answer |
|---|---|---|---|
| POST /external-vocabularies | ST201 Schema-violating request accepted | 413 | The multipart request is larger than 6 MB. |
| POST /external-vocabularies/content | ST202 Schema-valid request rejected | 400 | Unknown field 'ÅÜ񯽁' |
| POST /vocabularies | ST201 Schema-violating request accepted | 413 | The multipart request is larger than 6 MB. |
| POST /vocabularies | ST103 Undocumented status code | 401 | The request requires a valid bearer token. |
| POST /vocabularies/searches | ST202 Schema-valid request rejected | 400 | The version must be |
| POST /vocabularies/{vocabularyName}/versions | ST202 Schema-valid request rejected | 400 | The field 'descripti |
| POST /vocabularies/{vocabularyName}/versions | ST201 Schema-violating request accepted | 413 | The multipart request is larger than 6 MB. |
| POST /vocabularies/{vocabularyName}/versions | ST103 Undocumented status code | 401 | The request requires a valid bearer token. |
| GET /content/{vocabularyName} | ST103 Undocumented status code | 401 | The request requires a valid bearer token. |
| GET /content/{vocabularyName}/versions/{version} | ST202 Schema-valid request rejected | 400 | The path value '9223 |
| GET /content/{vocabularyName}/versions/{version} | ST103 Undocumented status code | 401 | The request requires a valid bearer token. |
| GET /external-vocabularies | ST202 Schema-valid request rejected | 400 | The value '922337203 |
| GET /vocabularies | ST202 Schema-valid request rejected | 400 | The value '262425974 |
| GET /vocabularies/{vocabularyName}/versions | ST202 Schema-valid request rejected | 400 | The value '922337203 |
| GET /vocabularies/{vocabularyName}/versions/{version} | ST202 Schema-valid request rejected | 400 | The path value '9223 |
| PATCH /vocabularies/{vocabularyName} | ST202 Schema-valid request rejected | 400 | Unknown field ''. |
| PATCH /vocabularies/{vocabularyName}/versions/{version} | ST202 Schema-valid request rejected | 400 | The path value '9223 |
| Stateful tests | ST202 Schema-valid request rejected | 400 | The array 'namespace |
| Stateful tests | ST103 Undocumented status code | 431 | The request headers are too large. |
| Stateful tests | ST103 Undocumented status code | 401 | The request requires a valid bearer token. |
| Stateful tests | ST103 Undocumented status code | 401 | The request requires a valid bearer token. |
| Stateful tests | ST103 Undocumented status code | 401 | The request requires a valid bearer token. |
| Stateful tests | ST103 Undocumented status code | 401 | The request requires a valid bearer token. |

## Explained by a decision

| Operation | Check | Decision | Reason |
|---|---|---|---|
| POST /external-vocabularies | ST202 Schema-valid request rejected | D9 | the OpenAPI types the file as binary; the decisions require valid Turtle |
| POST /vocabularies | ST202 Schema-valid request rejected | D9 | the OpenAPI types the file as binary; the decisions require valid Turtle |
| GET /vocabularies | ST201 Schema-violating request accepted | D19 | the name filter pattern is relaxed to ^[A-Za-z0-9]+$ |
| Stateful tests | ST201 Schema-violating request accepted | D51 | 413 (size) is checked before 400 (request shape), so an oversized body that also breaks the schema gets 413 |
