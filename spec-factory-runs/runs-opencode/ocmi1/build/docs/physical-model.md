# Physical RDF model

## Dataset and graphs

Fuseki stores dataset `vocabulary` in TDB2. This build writes only the dataset default graph. It creates no named graphs, so `physical-model.shacl.ttl` covers every stored record and there are no named-graph variants. Backups use N-Quads so a later named-graph addition remains representable.

## Record identifiers

| Record | RDF type | Subject IRI |
|---|---|---|
| Vocabulary | `vm:Vocabulary` | `urn:vm:vocabulary:<Name>` |
| Version | `vm:Version` | `urn:vm:version:<Name>:<n>` |
| External vocabulary | `vm:ExternalVocabulary` | `urn:vm:external:<Name>` |
| Conditional-write guard | `vm:WriteReceipt` | `urn:vm:receipt:<requestId>` |

`vm:` means `urn:vm:`. Names are inserted as RDF literals, not concatenated into query text. Jena `ParameterizedSparqlString` binds every value.

## Predicates

Vocabulary records carry `vm:name`, `vm:nameKey`, `vm:status`, `vm:latestVersion`, optional `vm:latestActiveVersion`, `vm:createdBy`, `vm:creationDate`, `vm:lastUpdateDate`, and `vm:referenceKey`.

Version records carry `vm:vocabularyName`, `vm:version`, `vm:description`, `vm:changelog`, `vm:status`, `vm:createdBy`, both timestamps, `vm:content`, `vm:contentSha256`, `vm:referenceKey`, and a temporary `vm:writeReceipt`.

External records carry `vm:name`, `vm:nameKey`, `vm:namespaceUri`, JSON-encoded `vm:aliasUrisJson`, optional `vm:sourceUri` and `vm:description`, `vm:createdBy`, `vm:creationDate`, `vm:content`, one to 21 `vm:referenceKey` values, and a temporary `vm:writeReceipt`.

Write guards carry `vm:requestId`, `vm:vocabularyName`, and `vm:creationDate`. The `vm:writeReceipt` value on a version or external record is a literal idempotency marker, not an IRI reference. Internal conditional updates also create a guard node. External registration keeps its marker on the external record and needs no separate guard node. Later writes and compaction remove guards and receipt properties older than one hour under D176.

## Access structures and bounds

TDB2 supplies its standard triple indexes. List operations filter, sort, count, and page in SPARQL. Every list has ORDER BY, LIMIT, and OFFSET. Lookup and aggregate queries have bounded LIMIT clauses. Reference resolution uses at most 101 rows for at most 100 input references. Uploads use at most four slots per backend. Conditional updates and receipts keep replicas stateless.

## Executable constraints

`physical-model.shacl.ttl` defines shapes for all four RDF types. It constrains required properties, cardinalities, name and URI forms, int32 ranges, timestamps, status values, content hashes, descriptions, and receipt bounds. `PhysicalModelTest` runs Jena SHACL against a stored-data graph, invalid mutations, and `live-model-subset.nq`. The 55-line live subset was exported on 27 December 2026 from fresh internal, external, version, and write-receipt records. It contains no named graphs and passes every shape. A different export can be tested with `-DphysicalModel.export=/path/export.nq`. Application tests separately enforce UTF-8 byte limits, JSON alias syntax, reference relations, and transaction behavior that SHACL alone cannot express.
