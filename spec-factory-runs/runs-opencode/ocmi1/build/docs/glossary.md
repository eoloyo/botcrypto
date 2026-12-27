# Vocabulary Manager glossary

The normative source is `input/decisions/glossary.md`. This build index maps that language to the CDM and every schema in `openapi-decided.yaml`.

## Terms

| Term | One-line definition | CDM class or attribute |
|---|---|---|
| Vocabulary | A named, versioned set of Turtle terms managed by the Governance Authority. | InternalVocabulary |
| Vocabulary version | An immutable numbered snapshot of content and metadata. | InternalVocabularyVersion |
| Vocabulary name | The case-insensitively unique identity, 3 to 64 characters matching `^[A-Z][a-zA-Z0-9]*$`. | InternalVocabulary.name, ExternalVocabulary.name |
| Version number | The system-assigned positive integer, starting at 1 and increasing by 1. | InternalVocabularyVersion.version |
| Latest version | The highest-numbered version, regardless of status. | InternalVocabulary.latestVersion |
| Latest ACTIVE version | The highest-numbered version whose own status is ACTIVE. | InternalVocabulary.latestActiveVersion |
| Vocabulary status | The lifecycle state of the whole vocabulary. | InternalVocabulary.status |
| Version status | The lifecycle state of one version. | InternalVocabularyVersion.status |
| Effectively deprecated | A version that is DEPRECATED or belongs to a DEPRECATED vocabulary. | Derived, not stored |
| Publish | Automatic storage as ACTIVE after successful validation in the same request. | Lifecycle event |
| Vocabulary content | The exact uploaded Turtle bytes of a version or external registration. | InternalVocabularyVersion.rdfContent, ExternalVocabulary.rdfContent |
| Description | Human-readable version text, derived from the latest version for vocabulary views. | InternalVocabularyVersion.description |
| Changelog | Human-readable text describing a version change. | InternalVocabularyVersion.changelog |
| Creation date | The UTC creation time of a vocabulary, version, or external registration. | creationDate |
| Last update date | The UTC time of the latest vocabulary, version, or status change. | lastUpdateDate |
| Creator | The token email, or preferred_username when email is absent. | createdBy, personal data |
| External vocabulary | A registered copy used to resolve external namespace references. | ExternalVocabulary |
| Namespace URI | The canonical absolute URI of an external vocabulary. | ExternalVocabulary.namespaceUri |
| Alias URI | Another absolute URI that resolves to the same external vocabulary. | ExternalVocabulary.aliasUris |
| Source URI | The optional origin of an external copy. | ExternalVocabulary.sourceUri |
| Vocabulary reference | A namespace declared by `@prefix` or `PREFIX` in uploaded Turtle. | Derived from content |
| Validation error | A blocking syntax or semantic problem; nothing is stored. | Transient validation report |
| Validation warning | A non-blocking creation result that is never stored. | VocabularyValidationWarning |
| Validation report | The transient list of issues returned by a failed creation. | Transient, not a CDM entity |
| Vocabulary search | A read-only batch metadata lookup by name and optional version. | API query, excluded from the domain model under D117 |
| External vocabulary search | A read-only lookup by canonical namespace or alias URI. | API query, excluded from the domain model under D117 |
| Governance Authority | The external actor whose users manage vocabularies. | GovernanceAuthority |
| Vocabulary management role | GA_VOCABULARY_VIEWER for reads or GA_VOCABULARY_ADMIN for reads and writes. | External authorization concept |
| Schema Manager | The external consumer of vocabulary metadata and content. | SchemaManager |

## CDM coverage

| CDM class | Build mapping |
|---|---|
| InternalVocabulary | Persistent vocabulary aggregate and `VocabularyCategory` view. |
| InternalVocabularyVersion | Persistent version aggregate and `VocabularyMetadata` view. |
| ExternalVocabulary | Persistent external registration and API schema of the same name. |
| VocabularyValidationWarning | Transient creation warning only. |
| VocabularySearch | API query wrapper, not a persistent domain entity. |
| ExternalVocabularySearch | API query wrapper, not a persistent domain entity. |
| GovernanceAuthority | External actor. |
| SchemaManager | External service. |

## Published schema coverage

| Schema | Meaning and CDM mapping |
|---|---|
| HealthStatus | UP, DEGRADED, or DOWN readiness value; infrastructure value object. |
| HealthResponse | Readiness wrapper around HealthStatus. |
| Problem | RFC 9457 error wrapper. |
| InputValidationProblem | Request-validation error wrapper. |
| VocabularyValidationProblem | Transient validation-error report. |
| ProblemIssue | Generic issue value object. |
| InputValidationIssue | Request-validation issue value object. |
| VocabularyValidationIssue | Syntax or semantic error value object. |
| VocabularyValidationWarning | CDM VocabularyValidationWarning, transient only. |
| VocabularyStatus | ACTIVE or DEPRECATED value set shared by vocabulary and version. |
| CreateVocabularyPayload | Multipart creation wrapper for InternalVocabularyVersion. |
| CreateNewVocabularyVersionPayload | Multipart new-version wrapper for InternalVocabularyVersion. |
| CreateExternalVocabularyPayload | Multipart registration wrapper for ExternalVocabulary. |
| ExternalVocabularyContentRequest | Namespace lookup wrapper for ExternalVocabulary. |
| ExternalVocabularySearchRequest | External search query wrapper. |
| VocabularySearchRequest | Internal search query wrapper. |
| VocabularySearchItemRequest | One internal search reference. |
| VocabularySearchResponse | Unpaged-link search result wrapper. |
| VocabularySearchItem | Search result pointing to InternalVocabularyVersion. |
| GetVocabularyListResponse | Page wrapper for VocabularyCategory. |
| GetExternalVocabularyListResponse | Page wrapper for ExternalVocabulary. |
| GetVocabularyVersionListResponse | Page wrapper for VocabularyMetadata. |
| CollectionPage | Generic page value object. |
| VocabularyCategory | InternalVocabulary view with latest-version values. |
| VocabularyMetadata | InternalVocabularyVersion view. |
| VocabularyVersionMetadataResponse | Creation wrapper adding transient validationWarnings. |
| ExternalVocabulary | ExternalVocabulary view. |
| VocabularyStatusPatchRequest | Status-change wrapper for InternalVocabulary or InternalVocabularyVersion. |
| ExternalVocabularySearchResponse | External search result wrapper. |

## Values and UI labels

| Stored or API value | UI label | Meaning |
|---|---|---|
| ACTIVE | Active | Available for use. |
| DEPRECATED | Deprecated | Use is discouraged; nothing is deleted. |
| UP | Not displayed as a business label | Store and required identity state are ready. |
| DEGRADED | Not displayed as a business label | Store answers but identity keys are unavailable. |
| DOWN | Not displayed as a business label | Readiness fails. |

| Field or concept | Wire value | UI label |
|---|---|---|
| Changelog | `changelog` | Change log |
| Creation date | `creationDate` | Date created |
| Last update date | `lastUpdateDate`; query and sort use `lastUpdated` | Last updated |
| Creator | `createdBy` | Creator, or Created by on the external list |
| Warning code | `code` | Warning code |
| Latest version | `version` on VocabularyCategory | Latest version |

A new vocabulary or version starts ACTIVE. Creating a version deprecates every older ACTIVE version. Manual PATCH operations change only their target status and reject a same-status request with 409. Deprecating a vocabulary does not rewrite its versions. Full transitions are normative in `input/decisions/glossary.md` and implemented in `logical-model.md`.
