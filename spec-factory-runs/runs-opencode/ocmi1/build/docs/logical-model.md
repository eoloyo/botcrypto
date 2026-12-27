# Logical data model

## Scope and source

This model implements decisions D2, D87, D97, and D117. It traces to `input/cdm/vocabulary-manager-be.md` and the decided glossary. Search requests and API wrappers are not domain entities. Validation reports and warnings are transient creation results, not stored entities.

## Entities

| Entity | Typed attributes | Candidate identifier | Relations |
|---|---|---|---|
| InternalVocabulary | name: Name; status: VocabularyStatus; latestVersion: PositiveInteger; latestActiveVersion: Optional PositiveInteger; createdBy: Creator; creationDate: UtcDateTime; lastUpdateDate: UtcDateTime | name, compared case-insensitively | Has 1..* InternalVocabularyVersion. GovernanceAuthority manages 0..*. |
| InternalVocabularyVersion | vocabularyName: Name; version: PositiveInteger; description: Text(1..1000); changelog: Text(1..1000); status: VocabularyStatus; createdBy: Creator; creationDate: UtcDateTime; lastUpdateDate: UtcDateTime; rdfContent: Turtle | (vocabularyName, version) | Belongs to exactly 1 InternalVocabulary. A new version deprecates every older ACTIVE version. |
| ExternalVocabulary | name: Name; namespaceUri: AbsoluteUri; aliasUris: List AbsoluteUri(0..20); sourceUri: Optional AbsoluteUri; description: Optional Text(1..1000); createdBy: Creator; creationDate: UtcDateTime; rdfContent: Turtle | name; normalized namespaceUri and every alias are separate unique lookup keys | GovernanceAuthority registers 0..*. SchemaManager resolves 0..*. |
| VocabularyValidationWarning | code: WarningCode; description: Text; location: Text | Transient, so no persistent identifier | Returned only by the creation operation that produced it. |
| GovernanceAuthority | authorityIdentifier: Identifier | authorityIdentifier | External actor that manages internal vocabularies and registers external vocabularies. |
| SchemaManager | serviceIdentifier: Identifier | serviceIdentifier | External service that resolves vocabulary metadata and content. |

`Creator` is personal data under D165. It is visible to Governance Authority staff and is never written to logs. `VocabularyStatus` and version status use only ACTIVE and DEPRECATED. `WarningCode` uses only externalReferenceSkipped, deprecatedVocabularyReference, and semanticReasoningSkipped. Syntax and semantic failures are validation errors, not warning codes.

## Diagram

```mermaid
classDiagram
    direction LR
    class GovernanceAuthority {
        Identifier authorityIdentifier
    }
    class InternalVocabulary {
        Name name
        VocabularyStatus status
        PositiveInteger latestVersion
        Optional~PositiveInteger~ latestActiveVersion
        Creator createdBy
        UtcDateTime creationDate
        UtcDateTime lastUpdateDate
    }
    class InternalVocabularyVersion {
        Name vocabularyName
        PositiveInteger version
        Text description
        Text changelog
        VocabularyStatus status
        Creator createdBy
        UtcDateTime creationDate
        UtcDateTime lastUpdateDate
        Turtle rdfContent
    }
    class ExternalVocabulary {
        Name name
        AbsoluteUri namespaceUri
        List~AbsoluteUri~ aliasUris
        Optional~AbsoluteUri~ sourceUri
        Optional~Text~ description
        Creator createdBy
        UtcDateTime creationDate
        Turtle rdfContent
    }
    class VocabularyValidationWarning {
        WarningCode code
        Text description
        Text location
    }
    class SchemaManager {
        Identifier serviceIdentifier
    }
    GovernanceAuthority "1" --> "0..*" InternalVocabulary : manages
    GovernanceAuthority "1" --> "0..*" ExternalVocabulary : registers
    InternalVocabulary "1" --> "1..*" InternalVocabularyVersion : has versions
    InternalVocabularyVersion "1" ..> "0..*" VocabularyValidationWarning : returns transient
    SchemaManager "1" --> "0..*" InternalVocabulary : resolves
    SchemaManager "1" --> "0..*" ExternalVocabulary : resolves
```

## Differences from the CDM

| CDM point | Decided build model | Decision |
|---|---|---|
| InternalVocabulary.description is stored. | Description belongs to the latest version and is derived for vocabulary views. | D25, D28 |
| Creator is absent. | createdBy is added to versions and external vocabularies and marked as personal data. | D27, D165 |
| Validation warnings are described as stored. | Errors and warnings are transient and are never stored. | D10, D117 |
| Warning codes include syntaxError and semanticError. | Those are error kinds. The warning code set is closed by D10. | D10, D207 |
| VocabularySearch and ExternalVocabularySearch are domain classes. | Search requests stay API wrappers and are excluded from the domain model. | D117 |
| Generic CDM naming guidance conflicts with decided wire names. | creationDate and lastUpdateDate keep their decided names. | D97, D117 |
| latestActiveVersion and content hashes are absent. | latestActiveVersion is derived state. SHA-256 and write receipts exist only in the physical model. | D5, D176, D194 |

The state transitions and UI label mappings are defined once in `glossary.md`. The RDF representation, identifiers, indexes, and executable constraints are in `physical-model.md` and `physical-model.shacl.ttl`.
