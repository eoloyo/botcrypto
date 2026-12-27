# Physical model — RDF store

The store is Apache Jena Fuseki 6.2.0 with dataset `vocabulary` (TDB2, union default graph). The service writes two named graphs:

| Named graph | Contents | SHACL shape |
|---|---|---|
| `urn:simpl:vocabulary-manager:graph:internal` | `vm:InternalVocabulary`, `vm:InternalVocabularyVersion`, `vm:Receipt` | `docs/shacl/vocabulary-shapes.ttl` (`InternalVocabularyShape`, `InternalVocabularyVersionShape`, `ReceiptShape`) |
| `urn:simpl:vocabulary-manager:graph:external` | `vm:ExternalVocabulary` | `docs/shacl/vocabulary-shapes.ttl` (`ExternalVocabularyShape`) |

Stored vocabulary content is Base64 in `vm:contentBase64` with SHA-256 in `vm:contentHash`. Writes are single conditional SPARQL updates: a write checks the latest version/status (and, for create, the case-insensitive name) and writes metadata, version, content and any cleanup of expired receipts in one transaction (D8, D82, D176). Receipts are kept for one hour and removed by later writes to the same vocabulary or by `scripts/compact.sh`.

Indexes used by the queries: type, vocabulary name/nameLower, version, status, creationDate, lastUpdateDate, namespaceKey, aliasKey. Every list query is bounded with ORDER BY/LIMIT/OFFSET and has a matching COUNT query (D85).
