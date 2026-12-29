# Logical data model

The logical model traces to the pinned CDM snapshot (`input/cdm/vocabulary-manager-be.md`,
D2). Class names follow the CDM where the glossary does not decide otherwise (D31).

## Concepts and their storage

| CDM class | Logical entity | Stored as |
| --- | --- | --- |
| InternalVocabulary | Vocabulary | One RDF resource per vocabulary in the graph `.../graph/internal`, with vm:name, vm:status, vm:createdBy, vm:creationDate, vm:lastUpdateDate, vm:latestVersion, vm:latestVersionIri, vm:latestDescription, vm:lastRequestId |
| InternalVocabularyVersion | Version | One RDF resource per version (`.../id/vocabulary/<Name>/versions/<n>`) with vm:name, vm:version, vm:description, vm:changelog, vm:status, vm:createdBy, vm:creationDate, vm:lastUpdateDate, vm:contentSha256, vm:requestId, and the content as one literal (D106) |
| ExternalVocabulary | External vocabulary | One RDF resource per registration in the graph `.../graph/external` with vm:name, vm:namespaceUri, vm:aliasUri (one triple per alias, order kept), vm:sourceUri, vm:description, vm:createdBy, vm:creationDate, vm:requestId, and the content as one literal |
| VocabularyValidationWarning | Validation error or warning | Not stored (D10): errors are the 400 problem body, warnings ride on the 201 response |
| VocabularySearch | Search request | Not stored; answered from the two graphs |
| ExternalVocabularySearch | External search request | Not stored; answered from the external graph |
| GovernanceAuthority | Actor | Not stored; the token claims identify the creator (D27) |

## Decisions that shape the model

- Two stored statuses, vocabulary and version, independent of each other (D3, D208).
- Latest version is the highest number whatever its status (D5); the denormalized
  latest-version fields on the vocabulary row make the list query one trip (D85).
- Version numbers are assigned by the service as highest plus one (D7); the conditional
  update guards on the expected latest version so two concurrent creates cannot both
  win (D43, D82).
- Integers are xsd:integer everywhere so parameters term-match (D91, D112, D203).
- Times are stored as xsd:dateTime in UTC (D58, D130, D160).
- Names in paths are case-sensitive and must match the stored name exactly (D54).
- The content bytes are stored as uploaded and returned as uploaded (D29, D70); the
  SHA-256 of the content supports the identical-version check (D194).
- Request ids mark the writes of one request so a retried conditional update can be
  told apart from a foreign write (D82, D171, D176).

## Physical notes

- Dataset `vocabulary` in Fuseki (E3), TDB2 backed (D156).
- A third, transient graph `.../graph/staging` holds the content literal of one write
  between the Graph Store protocol post and the guarded update that moves it into the
  internal or external graph. No read ever queries it and every write removes its own
  staging triples in the same update request.
- Namespace `https://simpl-programme.eu/vocabulary-manager/ns#` (vm), graph names and id
  base in `Sparql` (D87).
- Backup and restore work on the whole dataset directory (Q3, D89): restore loads into a
  new dataset, checks the triple count and only then replaces the old one, so later
  writes are never lost against an older backup.
