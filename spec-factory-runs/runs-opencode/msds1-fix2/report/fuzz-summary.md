# API fuzzing (step 70)

Schemathesis against `http://localhost:8196/v1`, contract `specs/api/vocabulary_openapi-tier1.yaml`, 30 examples per operation, seed 1. Known failures from `fuzz-known.yaml` are explained by a decision; the rest are findings.

Operations: 20. Failed checks: 20. Explained by a decision: 12. Findings: 8. Server errors: 0.

## Findings

| Operation | Check | Status | Server answer |
|---|---|---|---|
| POST /external-vocabularies/content | ST202 Schema-valid request rejected | 400 | Field 'ÅÜ񯽁' is not supported. |
| PATCH /vocabularies/{vocabularyName} | ST202 Schema-valid request rejected | 400 | Field '' is not supported. |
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
| POST /vocabularies | ST202 Schema-valid request rejected | D9 | the OpenAPI types the file as binary; the decisions require valid Turtle |
| POST /vocabularies/searches | ST202 Schema-valid request rejected | D91 | integers are 32-bit, 1 to 2147483647; larger values give 400 |
| POST /vocabularies/{vocabularyName}/versions | ST202 Schema-valid request rejected | D37 | description 1 to 1000 characters after trimming |
| GET /content/{vocabularyName}/versions/{version} | ST202 Schema-valid request rejected | D49 | a version in the path must be a positive integer |
| GET /external-vocabularies | ST202 Schema-valid request rejected | D22 | page at least 1, pageSize 1 to 100 |
| GET /vocabularies | ST201 Schema-violating request accepted | D19 | the name filter pattern is relaxed to ^[A-Za-z0-9]+$ |
| GET /vocabularies | ST202 Schema-valid request rejected | D22 | page at least 1, pageSize 1 to 100 |
| GET /vocabularies/{vocabularyName}/versions | ST202 Schema-valid request rejected | D22 | page at least 1, pageSize 1 to 100 |
| GET /vocabularies/{vocabularyName}/versions/{version} | ST202 Schema-valid request rejected | D49 | a version in the path must be a positive integer |
| PATCH /vocabularies/{vocabularyName}/versions/{version} | ST202 Schema-valid request rejected | D49 | a version in the path must be a positive integer |
| Stateful tests | ST202 Schema-valid request rejected | D38 | each search array has at least 1 entry when present; at most 100 URIs in total |
