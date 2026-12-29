# Glossary

Terms of the Vocabulary Manager with their one-line definition and the CDM class they
map to (DDD-03, D97). The CDM is the pinned snapshot `input/cdm/vocabulary-manager-be.md`.

| Term | Definition | CDM class |
| --- | --- | --- |
| Vocabulary | A reusable knowledge base in Turtle format, identified by a unique name, with a lifecycle status | InternalVocabulary |
| Internal vocabulary | A vocabulary managed in this component (as opposed to a cached external one) | InternalVocabulary |
| Vocabulary status | The lifecycle flag on the vocabulary itself: ACTIVE or DEPRECATED (D3) | InternalVocabulary.status |
| Version | An immutable snapshot of a vocabulary with its own number, description, change log and status | InternalVocabularyVersion |
| Version status | The lifecycle flag on one version: ACTIVE or DEPRECATED (D3) | InternalVocabularyVersion.status |
| Latest version | The version with the highest number, whatever its status (D5) | InternalVocabulary.latestVersion |
| Latest ACTIVE version | The highest-numbered version with version status ACTIVE (D5) | derived |
| Effectively deprecated | A version counts as deprecated when its own status or its vocabulary status is DEPRECATED (D3) | derived |
| Vocabulary content | The Turtle definition of a version, stored and downloaded as bytes (D29) | InternalVocabularyVersion.rdfContent |
| vocabularyFile | The upload form field that carries the vocabulary content (D29) | n/a (API field) |
| Description | Human-readable text that belongs to a version (D28) | InternalVocabularyVersion.description |
| Change log | Human-readable text that belongs to a version, required on every create (D32, D37) | InternalVocabularyVersion.changelog |
| Creator | The user who sent the create request: the email claim, or preferred_username (D27) | createdBy on InternalVocabularyVersion and ExternalVocabulary |
| External vocabulary | A cached copy of an external vocabulary registered for validation dependency resolution | ExternalVocabulary |
| Namespace URI | The canonical lookup key of an external vocabulary (D30) | ExternalVocabulary.namespaceUri |
| Alias URI | An alternate lookup key of an external vocabulary (D30, D56) | ExternalVocabulary.aliasUris |
| Vocabulary reference | A namespace declared with @prefix or PREFIX in uploaded content (D12) | derived |
| Validation error | A blocking problem found during syntax or semantic validation (D10) | VocabularyValidationWarning (error kind) |
| Validation warning | A non-blocking issue returned with the 201 response (D10) | VocabularyValidationWarning |
| Validation report | The transient list of validation issues of a failed upload (D14, D90) | VocabularyValidationWarning (error kind) |
| Vocabulary search | A read-only batch lookup of vocabulary metadata by name and optional version | VocabularySearch |
| External vocabulary search | A read-only batch lookup of external vocabularies by namespace or alias URI | ExternalVocabularySearch |
| Governance Authority | The external actor that manages the vocabulary lifecycle | GovernanceAuthority |
| Active / Deprecated | The UI labels for the stored values ACTIVE and DEPRECATED (D6, DDD-05) | value set mapping |

Value sets (DDD-04): the status values are ACTIVE and DEPRECATED in the CDM, the API
enums, the store and the acceptance criteria; the UI shows the labels Active and
Deprecated (D6).
