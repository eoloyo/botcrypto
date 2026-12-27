# Logical data model — Vocabulary Manager

The domain model follows the CDM in `input/cdm/vocabulary-manager-be.md`. Names use the glossary terms (creator = `createdBy`, last update date = `lastUpdateDate`, change log = `changelog`).

## Entities and attributes

| Entity | Identifier | Attributes | Relations | CDM class |
|---|---|---|---|---|
| InternalVocabulary | `name` (case-insensitive uniqueness through `nameLower`) | `name`, `nameLower`, `latestVersion`, `status`, `createdBy`, `creationDate`, `lastUpdateDate`, `creationId` | has 1..* InternalVocabularyVersion | InternalVocabulary |
| InternalVocabularyVersion | `(vocabularyName, version)` | `vocabularyName`, `version`, `description`, `changelog`, `status`, `createdBy`, `creationDate`, `lastUpdateDate`, `contentHash`, `contentBase64`, `writeId` | belongs to one InternalVocabulary; content is the stored Turtle bytes | InternalVocabularyVersion |
| ExternalVocabulary | `name` (namespace and aliases are unique lookup keys) | `name`, `nameLower`, `namespaceUri`, `namespaceKey`, `aliasUris`, `aliasKey`, `sourceUri`, `description`, `createdBy`, `creationDate`, `contentHash`, `contentBase64`, `creationId` | none; referenced by namespace during validation | ExternalVocabulary |
| Receipt | `receiptId` | `receiptId`, `receiptVocabulary`, `receiptTime` | transaction receipt for a conditional status write on one InternalVocabulary | implementation detail (not exposed) |
| VocabularyValidationWarning | transient | `code`, `description`, `location` | produced for an upload; returned in the 201 response only | VocabularyValidationWarning |
| VocabularySearch | request | `items[{name, version?}]` | read-only lookup of InternalVocabulary / versions | VocabularySearch |
| ExternalVocabularySearch | request | `namespaceUris[]`, `aliasUris[]` | read-only lookup of ExternalVocabulary | ExternalVocabularySearch |

```mermaid
classDiagram
  class InternalVocabulary {
    name
    latestVersion
    status
    createdBy
    creationDate
    lastUpdateDate
  }
  class InternalVocabularyVersion {
    vocabularyName
    version
    description
    changelog
    status
    contentBase64
  }
  class ExternalVocabulary {
    name
    namespaceUri
    aliasUris
    description
  }
  InternalVocabulary "1" --> "1..*" InternalVocabularyVersion : versions
  InternalVocabularyVersion "0..1" --> "0..1" InternalVocabularyVersion : deprecates older ACTIVE
```

## Value sets and mapping

- InternalVocabulary.status: `ACTIVE`, `DEPRECATED`; UI labels `Active`, `Deprecated`.
- InternalVocabularyVersion.status: `ACTIVE`, `DEPRECATED`; a version is *effectively deprecated* when its own status is `DEPRECATED` or its vocabulary status is `DEPRECATED` (D3). Deprecating a vocabulary does not rewrite versions (D208).
- Warning codes: `externalReferenceSkipped`, `deprecatedVocabularyReference`, `semanticReasoningSkipped` (reserved). D10 governs the closed set; `syntaxError` and `semanticError` from the older CDM are not warning codes.

## CDM differences recorded under D117/D207

- Typed attributes are used (`version` integer, dates as ISO-8601 UTC strings).
- Search request/response wrappers are not domain entities.
- Timestamps are `creationDate` and `lastUpdateDate` (not generic `updatedAt`).
- The CDM lists `syntaxError`/`semanticError` as warning codes; the build follows D10 instead (errors are blocking, not warnings).
- The CDM says warnings may be stored; the build returns them only in the creation response (D10, D14).
