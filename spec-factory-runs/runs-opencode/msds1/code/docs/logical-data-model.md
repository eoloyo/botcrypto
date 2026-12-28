# Logical data model

The logical data model is traced to `input/cdm/vocabulary-manager-be.md`
(snapshot commit 70f951f) and to the decisions in `input/decisions/decisions.md`.
Where the CDM and a decision differ, the decision wins (D2, D207).

## Store layout

The store is Apache Jena Fuseki with dataset `vocabulary`. Data is split into
four named graphs. The backend reads and writes them with HTTP SPARQL and the
Graph Store Protocol.

| Named graph | Content | CDM classes |
|---|---|---|
| `urn:vocab:manager:internal` | Internal vocabulary metadata and every version metadata record | `InternalVocabulary`, `InternalVocabularyVersion` |
| `urn:vocab:manager:content` | Uploaded Turtle bytes of internal versions, chunked in 256 KiB pieces | `InternalVocabularyVersion.rdfContent` |
| `urn:vocab:manager:external` | Registered external vocabulary metadata and lookup keys | `ExternalVocabulary` |
| `urn:vocab:manager:external-content` | Uploaded Turtle bytes of external vocabularies, chunked in 256 KiB pieces | `ExternalVocabulary` content |

The four SHACL shape files in `shacl/` describe the exact RDF terms per graph.
`ShaclValidationTest` validates data written by the store against them.

## Entities and attributes

### InternalVocabulary

CDM attributes: `name`, `latestVersion`, `status`, `description`,
`creationDate`, `lastUpdateDate`.

| CDM attribute | RDF term in `urn:vocab:manager:internal` | API field | Notes |
|---|---|---|---|
| `name` | `vm:name` | `name`, path parameter `vocabularyName` | Unique case-insensitively, 3 to 64 characters, `^[A-Z][a-zA-Z0-9]*$` (D37). |
| `latestVersion` | `vm:latestVersion` (xsd:integer) | `version` | Highest version number regardless of status (D5). |
| `status` | `vm:status` | `status` | Value set `ACTIVE`, `DEPRECATED` (D3). |
| `latestDescription` | `vm:latestDescription` | `description` | The description of the latest version (D28). |
| `createdBy` | `vm:createdBy` | `createdBy` | Email claim or preferred_username. Personal data per D165. Not written to logs. |
| `creationDate` | `vm:creationDate` | `creationDate` | UTC ISO 8601. |
| `lastUpdateDate` | `vm:lastUpdateDate` | `lastUpdateDate` | UTC ISO 8601. |
| internal concurrency token | `vm:lastChangeId` | not exposed | Replaced by every conditional write; used for optimistic checks (D82). |

The CDM attribute `InternalVocabulary.description` is not stored separately.
The vocabulary shows the description of its latest version (D28).

### InternalVocabularyVersion

CDM attributes: `version`, `description`, `changelog`, `rdfContent`, `status`,
`creationDate`, `lastUpdateDate`.

| CDM attribute | RDF term | API field | Notes |
|---|---|---|---|
| identity | `urn:vocab:manager:version:<Name>:<n>` | `href` | One resource per version. |
| `version` | `vm:version` (xsd:integer) | `version` | Assigned by the system, starting at 1 (D7). |
| `description` | `vm:description` | `description` | 1 to 1000 characters after trimming. |
| `changelog` | `vm:changelog` | `changelog` | 1 to 1000 characters after trimming. |
| `status` | `vm:status` | `status` | `ACTIVE` or `DEPRECATED` (D4). |
| `createdBy` | `vm:createdBy` | `createdBy` | Personal data per D165. |
| `creationDate` | `vm:creationDate` | `creationDate` | UTC ISO 8601. |
| `lastUpdateDate` | `vm:lastUpdateDate` | `lastUpdateDate` | UTC ISO 8601. |
| content hash | `vm:contentSha256` | not exposed | SHA-256 of the uploaded bytes. Equal hashes count as equal bytes (D46, D194). |
| content reference | `vm:name`, `vm:version` in the content graph | `contentHref` | The content graph is keyed by name and version. |
| internal concurrency token | `vm:lastChangeId` | not exposed | Optimistic condition token (D82). |

`rdfContent` is stored as a `vm:Content` resource with one or more
`vm:ContentChunk` resources in `urn:vocab:manager:content`. A chunk has
`vm:index` (xsd:integer) and `vm:data` (base64 string over 256 KiB slices).
The bytes are reassembled in chunk order and returned unchanged (D29, D106).

### ExternalVocabulary

CDM attributes: `name`, `namespaceUri`, `aliasUris`, `sourceUri`,
`description`, `creationDate`.

| CDM attribute | RDF term in `urn:vocab:manager:external` | API field | Notes |
|---|---|---|---|
| `name` | `vm:name` | `name` | Unique case-insensitively. |
| `namespaceUri` | `vm:namespaceUri` | `namespaceUri` | Absolute URI (D73). |
| `aliasUris` | `vm:aliasUrisJson` plus `vm:normalizedKey` per lookup key | `aliasUris` | Stored as a JSON string for the response and as normalized keys for duplicate checks. Zero to 20 aliases, unique and different from the namespace (D56). |
| `sourceUri` | `vm:sourceUri` | `sourceUri` | Optional. |
| `description` | `vm:description` | `description` | Optional, at most 1000 characters. |
| `createdBy` | `vm:createdBy` | `createdBy` | Personal data per D165. |
| `creationDate` | `vm:creationDate` | `creationDate` | UTC ISO 8601. |
| internal concurrency token | `vm:lastChangeId` | not exposed | Optimistic condition token (D82). |

External content is stored in `urn:vocab:manager:external-content` as
`vm:Content` with chunks, keyed by `vm:name`.

### VocabularyValidationWarning

CDM class attributes: `warningCode`, `description`, `location`.

Warnings are computed during creation and returned inline in the 201 response
as `validationWarnings`. They are not stored (D14). The CDM class maps to the
API schema `VocabularyValidationWarning`. The closed warning set is
`externalReferenceSkipped` and `deprecatedVocabularyReference`; the CDM values
`syntaxError` and `semanticError` are validation error kinds, not warning codes
(D10). `semanticReasoningSkipped` is reserved and not emitted in this build.

### VocabularySearch and ExternalVocabularySearch

Both are read-only queries, not stored entities. They map to
`POST /v1/vocabularies/searches` and `POST /v1/external-vocabulary/searches`
and to the response schemas `VocabularySearchResponse` and
`ExternalVocabularySearch` request shapes. Missing names or versions are
omitted from the internal search response (D38, D68).

### External actors and services

`GovernanceAuthority` is represented by Keycloak realm roles
`GA_VOCABULARY_VIEWER` and `GA_VOCABULARY_ADMIN` (D16).
`SchemaManager` is an external consumer of the search and content operations.
No outgoing call to Schema Manager exists in this build.

## State models

### Vocabulary status

| From | To | Trigger |
|---|---|---|
| none | `ACTIVE` | `POST /v1/vocabularies` succeeds |
| `ACTIVE` | `DEPRECATED` | `PATCH /v1/vocabularies/{vocabularyName}` |
| `DEPRECATED` | `ACTIVE` | `PATCH /v1/vocabularies/{vocabularyName}` |
| same | same | 409 conflict, no change |

Changing vocabulary status never changes a version status (D3, D208).

### Version status

| From | To | Trigger |
|---|---|---|
| none | `ACTIVE` | `POST /v1/vocabularies` or `POST .../versions` succeeds |
| `ACTIVE` | `DEPRECATED` | newer version created, or `PATCH .../versions/{version}` |
| `DEPRECATED` | `ACTIVE` | `PATCH .../versions/{version}` |
| same | same | 409 conflict, no change |

A version is effectively deprecated when its own status is `DEPRECATED` or the
vocabulary status is `DEPRECATED`. This is derived, never stored (D3).

## CDM differences recorded for the owners

The following differences between this build and the CDM snapshot are kept as
owner points (D2, D207):

1. `VocabularyValidationWarning` entries are not persisted.
2. Warning codes use the D10 closed set, not the CDM list.
3. `InternalVocabulary.description` is removed in favour of the latest
   version description (D28).
4. `createdBy` is personal data and is not encrypted at rest in this build
   because platform storage owns encryption (D165, D185).
