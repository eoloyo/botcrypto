# SHACL shapes

These shapes describe the RDF written by the Vocabulary Manager store.
There is one shape file per named graph:

| Named graph | Shape file |
|---|---|
| `urn:vocab:manager:internal` | `internal-shapes.ttl` |
| `urn:vocab:manager:content` | `content-shapes.ttl` |
| `urn:vocab:manager:external` | `external-shapes.ttl` |
| `urn:vocab:manager:external-content` | `external-content-shapes.ttl` |

`ShaclValidationTest` in the backend test suite validates data written by
`VocabularyStore` against these shapes. A negative test checks that a missing
required property is reported as a violation.
