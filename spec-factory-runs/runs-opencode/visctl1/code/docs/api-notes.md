# API notes

The API lives under `/v1` (E2). The contract as served is `GET /v1/openapi.yaml`; it is
the published contract with the decided changes applied (D79): 401 and 403 on every
secured operation, pageSize at most 100, the relaxed name filter, createdBy on the
version objects, field lengths on the create payloads and at most 20 alias URIs.

## Operations

All paths are the full paths of `input/INTERFACES.md`. Every operation except
`GET /v1/health` and `GET /v1/openapi.yaml` requires a bearer token.

| Operation | Path | Roles (D16) |
| --- | --- | --- |
| List vocabularies | GET /v1/vocabularies | viewer, admin |
| Create vocabulary | POST /v1/vocabularies | admin |
| Search vocabularies | POST /v1/vocabularies/searches | viewer, admin |
| Get vocabulary | GET /v1/vocabularies/{name} | viewer, admin |
| Change vocabulary status | PATCH /v1/vocabularies/{name} | admin |
| List versions | GET /v1/vocabularies/{name}/versions | viewer, admin |
| Create version | POST /v1/vocabularies/{name}/versions | admin |
| Get version | GET /v1/vocabularies/{name}/versions/{version} | viewer, admin |
| Change version status | PATCH /v1/vocabularies/{name}/versions/{version} | admin |
| Download latest content | GET /v1/content/{name} | viewer, admin |
| Download version content | GET /v1/content/{name}/versions/{version} | viewer, admin |
| List external vocabularies | GET /v1/external-vocabularies | viewer, admin |
| Register external vocabulary | POST /v1/external-vocabularies | admin |
| Search external vocabularies | POST /v1/external-vocabulary/searches | viewer, admin |
| Download external content by namespace | POST /v1/external-vocabularies/content | viewer, admin |
| Download external content by name | GET /v1/external-vocabularies/{name}/content | viewer, admin |
| Get external vocabulary | GET /v1/external-vocabularies/{name} | viewer, admin |
| Remove external vocabulary | DELETE /v1/external-vocabularies/{name} | admin |
| Health | GET /v1/health | none |

## Conventions the build adds to the published contract

- Problems are RFC 9457 bodies with the Belgif or Simpl problem types (D48). Validation
  issues carry `in`, `name` and a free-form `location` (D65).
- The order of checks is decided (D51 for writes, D162 for reads, D206 for the routing
  table): method and path firewall, then token (401), then role (403), then Accept
  (406), then content type (415), then size (413), then field and part checks (400),
  then the store.
- Writes are conditional updates guarded by the expected latest version and status plus
  a requestId marker, with read-back verification and retries with backoff (D82, D157).
  A lost race returns 409.
- Nothing is stored on any failure (D8).
- Downloads return `Content-Type: text/turtle` with the bytes as uploaded (D29, D70).
- Paging links (self, first, prev, next, last) keep the request parameters (D78, D111).
- The store being unreachable maps to 503 with
  `urn:problem-type:belgif:serviceUnavailable`, detail
  `The vocabulary store is not available. Retry later.` and `Retry-After: 5` (D44).
  This includes failures the framework raises around a transaction.

## Error texts

The decided texts live in `Problems` (backend) and `src/texts.ts` (UI). Problem types
the contract uses, with the UI text for each, are covered by one UI test each (see
TRACEABILITY.md).
