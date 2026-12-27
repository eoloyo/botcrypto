# API fuzzing (step 70)

Schemathesis against `http://localhost:8196/v1`, contract `specs/api/vocabulary_openapi-tier1.yaml`, 30 examples per operation, seed 1. Known failures from `fuzz-known.yaml` are explained by a decision; the rest are findings.

Operations: 20. Failed checks: 21. Explained by a decision: 6. Findings: 15. Server errors: 0.

## Findings

| Operation | Check | Status | Server answer |
|---|---|---|---|
| POST /external-vocabularies/content | ST202 Schema-valid request rejected | 400 | Unknown input 'ÅÜ񯽁'. |
| POST /vocabularies/searches | ST202 Schema-valid request rejected | 400 | Version must be a po |
| GET /content/{vocabularyName}/versions/{version} | ST202 Schema-valid request rejected | 400 | Version must be a po |
| GET /external-vocabularies | ST202 Schema-valid request rejected | 400 | Value must be a whol |
| GET /vocabularies | ST202 Schema-valid request rejected | 400 | Value is outside the |
| GET /vocabularies/{vocabularyName}/versions | ST202 Schema-valid request rejected | 400 | Value must be a whol |
| GET /vocabularies/{vocabularyName}/versions/{version} | ST202 Schema-valid request rejected | 400 | Version must be a po |
| PATCH /vocabularies/{vocabularyName} | ST202 Schema-valid request rejected | 400 | Unknown input ''. |
| PATCH /vocabularies/{vocabularyName}/versions/{version} | ST202 Schema-valid request rejected | 400 | Version must be a po |
| Stateful tests | ST202 Schema-valid request rejected | 400 | Array must contain a |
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
| POST /vocabularies/{vocabularyName}/versions | ST202 Schema-valid request rejected | D37 | description 1 to 1000 characters after trimming |
| POST /vocabularies/{vocabularyName}/versions | ST201 Schema-violating request accepted | D51 | 413 (size) is checked before 400 (request shape), so an oversized body that also breaks the schema gets 413 |
| GET /vocabularies | ST201 Schema-violating request accepted | D19 | the name filter pattern is relaxed to ^[A-Za-z0-9]+$ |
