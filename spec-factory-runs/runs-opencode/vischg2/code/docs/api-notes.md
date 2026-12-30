# API notes

The API is the decided contract: the published tier 1 OpenAPI
(`input/specs/api/vocabulary_openapi-tier1.yaml`) plus the decided changes of
D79 and D110. The document as served is `backend/src/main/resources/openapi-decided.yaml`,
served at `GET /v1/openapi.yaml` (public, like `/v1/health`). The decided
differences are listed in its `info.description` and in `fuzz-known.yaml` for
the fuzzing step.

Base path: `/v1`. All paths are exactly the full paths of `input/INTERFACES.md`.

## Operations

| Method | Path | Notes |
|---|---|---|
| GET | `/v1/vocabularies` | List with `name` filter (relaxed pattern, D19), `status`, `creationDate`, `lastUpdated`, `sort`, `page`, `pageSize` (at most 100, D22) |
| POST | `/v1/vocabularies` | Multipart: `name`, `description`, file part `vocabularyFile`, optional `changelog` (D211: left out, version 1 gets 'Initial version.'). 201 with the version body, `Location` header |
| GET | `/v1/vocabularies/{name}` | One vocabulary with its latest version |
| PATCH | `/v1/vocabularies/{name}` | Status change, JSON body `{"status": ...}`; conditional on the status read (D82); cascades to the versions (D214) |
| GET | `/v1/vocabularies/{name}/versions` | Version list, paged |
| POST | `/v1/vocabularies/{name}/versions` | New version, multipart like create; deprecates older ACTIVE versions in the same store transaction (D4) |
| GET | `/v1/vocabularies/{name}/versions/{version}` | One version |
| PATCH | `/v1/vocabularies/{name}/versions/{version}` | Version status change (D160); to ACTIVE refused while the vocabulary is DEPRECATED: 409, detail "Vocabulary '<Name>' is deprecated. Set the vocabulary to ACTIVE first.", nothing changes (D216) |
| POST | `/v1/vocabularies/searches` | Internal search, JSON `{"items": [{"name": ..., "version": optional}]}` |
| GET | `/v1/content/{name}` | Download the latest version, `Content-Type: text/turtle` exactly, bytes as uploaded (D29, D70) |
| GET | `/v1/content/{name}/versions/{version}` | Download one version |
| GET | `/v1/external-vocabularies` | List external vocabularies, paged |
| POST | `/v1/external-vocabularies` | Register: multipart `name`, `namespaceUri`, one `aliasUris` part per URI (at most 20, D56), optional `sourceUri`, `description`, file part `vocabularyFile` |
| GET | `/v1/external-vocabularies/{name}` | One external vocabulary |
| DELETE | `/v1/external-vocabularies/{name}` | Hard delete with content and aliases (D41) |
| GET | `/v1/external-vocabularies/{name}/content` | Download the cached external content |
| POST | `/v1/external-vocabularies/content` | Download by namespace URI, JSON body |
| POST | `/v1/external-vocabulary/searches` | External search by namespace or alias URIs |
| GET | `/v1/health` | Public health; `UP` when the store answers within the bound (D134), `DEGRADED` otherwise |
| GET | `/v1/openapi.yaml` | The decided contract document |

## Error format

Every error is `application/problem+json` (D158). Types (D48): belgif URNs for
400, 404, 500, 503; simpl URNs for 401, 403, 409, 413, 415; 414 and 431 use
simpl URNs (type free, D55). 400 bodies carry `issues` with `in` and `name`;
array elements are named `<array>[<index>]` (D110, D182). 503 carries
`Retry-After: 5` (D44). The exact detail texts the decisions fix are implemented
as decided; free texts are listed in the UI notes.

## Limits (Q2)

| Limit | Value | Answer above |
|---|---|---|
| vocabularyFile part | 5 MB (5242880 bytes) | 413 with one issue `vocabularyFile` (D15, D169) |
| Whole multipart request | 6 MB | 413 without issues (D76) |
| JSON body | 1 MB | 413, detail "The request body is larger than 1 MB." (D150) |
| Multipart parts | 64 | 400, one issue `body` named `body`, before the unknown-field check; every part counts, also a part with an empty name and the file (D110, D169, D215) |
| pageSize | 100 | 400 (D22) |
| name | 3 to 64, `^[A-Z][a-zA-Z0-9]*$` | 400 (D37) |
| description, changelog | 1 to 1000 after trimming | 400 (D37, D56) |
| aliasUris | 20, no duplicates | 400 (D56) |
| Request target / head | 8192 bytes | 414 / 431 (D158, D178; threshold is the build's choice, see DEVIATIONS.md) |
| Concurrent uploads per instance | 4 | 503 with Retry-After 5 (D92) |

## Concurrency

Writes are conditional store updates (D82): a create inserts only when no
vocabulary with that name (case-insensitive) exists; a new version inserts only
when the latest version is still the one read; a status change only when the
status is still the one read. A version status change to ACTIVE is guarded on
the vocabulary status too, so a version is never made ACTIVE in a DEPRECATED
vocabulary, also when a deprecation of the vocabulary arrives at the same time
(D216). When the guard fails the service re-reads and
retries at most 5 times with fixed backoff (D157), then 503 (D44). A write that
times out may already be stored, always as a whole (D44). Each write carries a
receipt that proves which request wrote (D176).

## Validation of uploads (D9)

Syntax: the file must parse as Turtle; the first parse error is one issue with
location `line N, column M`. Semantics S1 to S6 run on the parsed file, all
errors are returned in one response. S7 (references) classifies every declared
namespace as internal or external: internal references to a missing vocabulary
or version are errors, a reference to an effectively deprecated version is a
blocking error too (rule S8, D212, text of D47) and unresolvable external
namespaces are warnings (D10, D12). The
reference check asks the store once per upload (Q5).
