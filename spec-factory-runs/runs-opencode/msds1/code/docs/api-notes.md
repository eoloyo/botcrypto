# API notes

## Contract

The server path is `/v1` and the API base URL on the host is
`http://localhost:8196/v1`. The decided OpenAPI document is served at
`GET /v1/openapi.yaml` and is also stored in `docs/openapi-decided.yaml`.
The published input contract is `input/specs/api/vocabulary_openapi-tier1.yaml`.
Where they differ, the decisions win (D79, D91, D203).

The component also serves `GET /v1/health` without a token. All other
operations require a valid Keycloak JWT and a realm role (D16, D17).

## Operations

| Method | Path | Role |
|---|---|---|
| GET | `/v1/health` | public |
| GET | `/v1/vocabularies` | reader or admin |
| POST | `/v1/vocabularies` | admin |
| POST | `/v1/vocabularies/searches` | reader or admin |
| GET | `/v1/vocabularies/{vocabularyName}` | reader or admin |
| PATCH | `/v1/vocabularies/{vocabularyName}` | admin |
| GET | `/v1/vocabularies/{vocabularyName}/versions` | reader or admin |
| POST | `/v1/vocabularies/{vocabularyName}/versions` | admin |
| GET | `/v1/vocabularies/{vocabularyName}/versions/{version}` | reader or admin |
| PATCH | `/v1/vocabularies/{vocabularyName}/versions/{version}` | admin |
| GET | `/v1/content/{vocabularyName}` | reader or admin |
| GET | `/v1/content/{vocabularyName}/versions/{version}` | reader or admin |
| GET | `/v1/external-vocabularies` | reader or admin |
| POST | `/v1/external-vocabularies` | admin |
| POST | `/v1/external-vocabulary/searches` | reader or admin |
| POST | `/v1/external-vocabularies/content` | reader or admin |
| GET | `/v1/external-vocabularies/{name}` | reader or admin |
| GET | `/v1/external-vocabularies/{name}/content` | reader or admin |
| DELETE | `/v1/external-vocabularies/{name}` | admin |

`HEAD` and `OPTIONS` on declared paths return 405 with `Allow`. An undeclared
method on a declared path returns 405 with `Allow` before authentication.
TRACE returns 405 with `Allow` on a declared path and 405 without `Allow` on an
unknown path. An unknown path returns 404. All of these are
`application/problem+json` (D67, D126, D139, D172, D178).

## Problem types

`application/problem+json` bodies use `urn:problem-type:belgif:...` for 400,
404, 500 and 503 and `urn:problem-type:simpl:...` for 401, 403, 409, 413, 415,
406, 405, 414 and 431 (D48).

| Status | Type |
|---|---|
| 400 | `urn:problem-type:belgif:badRequest` with issues for validation reports |
| 401 | `urn:problem-type:simpl:unauthorized` |
| 403 | `urn:problem-type:simpl:forbidden` |
| 404 | `urn:problem-type:belgif:resourceNotFound` |
| 405 | `urn:problem-type:simpl:methodNotAllowed` |
| 406 | `urn:problem-type:simpl:notAcceptable` |
| 409 | `urn:problem-type:simpl:conflict` |
| 413 | `urn:problem-type:simpl:payloadTooLarge` |
| 414 | `urn:problem-type:simpl:uriTooLong` |
| 415 | `urn:problem-type:simpl:unsupportedMediaType` |
| 431 | `urn:problem-type:simpl:headersTooLarge` |
| 500 | `urn:problem-type:belgif:internalServerError` |
| 503 | `urn:problem-type:belgif:serviceUnavailable`, `Retry-After: 5` |

The UI maps each type to the decided text. `urn:problem-type:...` splitting is
done on `:` so that the full type is matched and not just the last token.

## Validation and order of checks

Checks run in this order for a request (D51, D63, D67, D139):

1. URI and header size limits.
2. Method and path routing.
3. Authentication and role.
4. `Accept` and `Content-Type`.
5. Request size limits: 6 MB whole multipart, 5 MB file part, 1 MB JSON.
6. Multipart shape: at most 64 parts, no empty part name, no unknown field,
   no repeated single-valued field.
7. Field rules: name, description, changelog, version field rejected.
8. Resource existence (404).
9. Conflict checks: case-insensitive name, namespace, aliases, identical
   version content and description.
10. Turtle syntax validation, then semantic rules S1 to S7 and warnings.
11. Conditional store write with retry on a lost race.

A create or version request with a file over 5 MB returns 413 with one issue
named `vocabularyFile`. A whole request over 6 MB returns 413 without issues
before shape checks. Validation errors are returned in one report of at most
1000 issues with `truncated: true` when more exist (D9, D10, D125, D169).

## Paging, filtering and search

List endpoints use `page` (default 1) and `pageSize` (default 20, maximum 100)
with `ORDER BY`, `LIMIT` and `OFFSET` in the store and a separate count query
(D22, D85). Paging links put `page` and `pageSize` first, then other
parameters in request order (D110). Filters are `name`, `status`,
`creationDate` and `lastUpdated`; sort values are `name`, `status`,
`creationDate` and `lastUpdated`, optionally prefixed with `-` (D20, D23).

The internal search takes 1 to 100 items in request order and is not paged.
The external search takes `namespaceUris` and/or `aliasUris` with at most 100
URIs in total. Both return page 1 and pageSize 100 with no paging links (D38).

## Content downloads

Content endpoints return the stored bytes with `Content-Type: text/turtle` and
`Content-Disposition: attachment; filename="<Name>.ttl"` for the latest
version or `"<Name>-v<n>.ttl"` for a specific version (D29). Hrefs and
`Location` values are relative to the API base.

## CORS and gateway

The UI and API share one origin through the proxy, so CORS is not enabled.
In production the Tier 1 gateway applies the same role checks before the
component, while the component keeps its own checks so the rules are testable
without a gateway (D17, D185).
