# API fuzzing (step 70)

Schemathesis against `http://localhost:8196/v1`, contract `specs/api/vocabulary_openapi-tier1.yaml`, 30 examples per operation, seed 1. Known failures from `fuzz-known.yaml` are explained by a decision; the rest are findings.

Operations: 20. Failed checks: 40. Explained by a decision: 7. Findings: 33. Server errors: 14.

## Findings

| Operation | Check | Status | Server answer |
|---|---|---|---|
| POST /external-vocabularies | ST101 Server error | 500 | Internal Server Error |
| POST /external-vocabularies/content | ST121 Server error on Accept header | 500 | Malformed `Accept: ;` returned 500, expected a non-5xx response such as 406 Not Acceptable |
| POST /external-vocabularies/content | ST202 Schema-valid request rejected | 400 | Unknown field 'ÅÜ񯽁' |
| POST /external-vocabulary/searches | ST121 Server error on Accept header | 500 | Malformed `Accept: ;` returned 500, expected a non-5xx response such as 406 Not Acceptable |
| POST /vocabularies | ST101 Server error | 500 | Internal Server Error |
| POST /vocabularies/searches | ST101 Server error | 500 | Internal Server Error |
| POST /vocabularies/searches | ST202 Schema-valid request rejected | 400 | The version must be |
| POST /vocabularies/{vocabularyName}/versions | ST121 Server error on Accept header | 500 | Malformed `Accept: ;` returned 500, expected a non-5xx response such as 406 Not Acceptable |
| POST /vocabularies/{vocabularyName}/versions | ST101 Server error | 500 | Internal Server Error |
| POST /vocabularies/{vocabularyName}/versions | ST103 Undocumented status code | 401 | Authentication is required. |
| GET /content/{vocabularyName} | ST121 Server error on Accept header | 500 | Malformed `Accept: ;` returned 500, expected a non-5xx response such as 406 Not Acceptable |
| GET /content/{vocabularyName} | ST103 Undocumented status code | 401 | Authentication is required. |
| GET /content/{vocabularyName}/versions/{version} | ST202 Schema-valid request rejected | 400 | The version must be |
| GET /content/{vocabularyName}/versions/{version} | ST103 Undocumented status code | 401 | Authentication is required. |
| GET /external-vocabularies | ST202 Schema-valid request rejected | 400 | The value must be be |
| GET /health | ST121 Server error on Accept header | 500 | Internal Server Error |
| GET /vocabularies | ST202 Schema-valid request rejected | 400 | The value must be be |
| GET /vocabularies/{vocabularyName}/versions | ST202 Schema-valid request rejected | 400 | The value must be be |
| GET /external-vocabularies/{name} | ST121 Server error on Accept header | 500 | Malformed `Accept: ;` returned 500, expected a non-5xx response such as 406 Not Acceptable |
| GET /vocabularies/{vocabularyName} | ST121 Server error on Accept header | 500 | Malformed `Accept: ;` returned 500, expected a non-5xx response such as 406 Not Acceptable |
| GET /vocabularies/{vocabularyName}/versions/{version} | ST202 Schema-valid request rejected | 400 | The version must be |
| PATCH /vocabularies/{vocabularyName} | ST121 Server error on Accept header | 500 | Malformed `Accept: ;` returned 500, expected a non-5xx response such as 406 Not Acceptable |
| PATCH /vocabularies/{vocabularyName} | ST202 Schema-valid request rejected | 400 | Unknown field ''. |
| PATCH /vocabularies/{vocabularyName}/versions/{version} | ST202 Schema-valid request rejected | 400 | The version must be |
| GET /external-vocabularies/{name}/content | ST121 Server error on Accept header | 500 | Malformed `Accept: ;` returned 500, expected a non-5xx response such as 406 Not Acceptable |
| DELETE /external-vocabularies/{name} | ST121 Server error on Accept header | 500 | Malformed `Accept: ;` returned 500, expected a non-5xx response such as 406 Not Acceptable |
| Stateful tests | ST202 Schema-valid request rejected | 400 | The array 'namespace |
| Stateful tests | ST103 Undocumented status code | 401 | Authentication is required. |
| Stateful tests | ST103 Undocumented status code | 401 | Authentication is required. |
| Stateful tests | ST103 Undocumented status code | 401 | Authentication is required. |
| Stateful tests | ST103 Undocumented status code | 401 | Authentication is required. |
| Stateful tests | ST103 Undocumented status code | 401 | Authentication is required. |
| Stateful tests | ST103 Undocumented status code | 401 | Authentication is required. |

## Explained by a decision

| Operation | Check | Decision | Reason |
|---|---|---|---|
| POST /external-vocabularies | ST202 Schema-valid request rejected | D9 | the OpenAPI types the file as binary; the decisions require valid Turtle |
| POST /external-vocabularies | ST201 Schema-violating request accepted | D51 | 413 (size) is checked before 400 (request shape), so an oversized body that also breaks the schema gets 413 |
| POST /vocabularies | ST202 Schema-valid request rejected | D9 | the OpenAPI types the file as binary; the decisions require valid Turtle |
| POST /vocabularies | ST201 Schema-violating request accepted | D51 | 413 (size) is checked before 400 (request shape), so an oversized body that also breaks the schema gets 413 |
| POST /vocabularies/{vocabularyName}/versions | ST202 Schema-valid request rejected | D37 | changelog 1 to 1000 characters after trimming |
| POST /vocabularies/{vocabularyName}/versions | ST201 Schema-violating request accepted | D51 | 413 (size) is checked before 400 (request shape), so an oversized body that also breaks the schema gets 413 |
| GET /vocabularies | ST201 Schema-violating request accepted | D19 | the name filter pattern is relaxed to ^[A-Za-z0-9]+$ |
