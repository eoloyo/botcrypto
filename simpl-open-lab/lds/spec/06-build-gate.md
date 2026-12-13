# Step 6 — Independent build gate (result)

Run on 2026-12-13 (~16:11 CET / 15:11 UTC) against a freshly built Simpl stack in this container,
not the writer's caches. Closes DEC-01 (real SHACL + real FC publish).

## Environment
`01-setup.sh` cloned + Maven-built the Simpl services (incl. `catalogue-be` `fc-service-server.jar`);
Postgres 16 on :5433, Neo4j 5.26 on :7687/:7474, the quality-scoring stub on :8085, and `catalogue-be`
on :8081 with the `simpl#` ontology + `test-schema.ttl` shape loaded and the named `DataSchema`
registered (resource_type `Data`, version `21`).

## Checks

| Check | Result |
|---|---|
| `catalogue-be` up (`GET /self-descriptions`) | **200** |
| Control: publish lab `default-sd.json` | **201**, `status: active`, quality classification **A** |
| Publish mirrored `lds-corpus-europarl-en-fr` | **201**, class **A**, `has-title` PASSED |
| Publish mirrored `lds-corpus-eurlex-de` | **201**, class **A**, PASSED |
| Publish mirrored `lds-mlmodel-ner-multi` | **201**, class **A**, PASSED |
| `GET /self-descriptions` totalCount | **1 → 4** (control + 3 mirrored) |

**Verdict: PASS.** The LanguageDCAT-AP → `simpl:DataOffering` crosswalk (CW-001..011) produces SDs the
real Simpl Federated Catalogue validates (SHACL) and stores. The offline structural validator
(`validate_sd`) agreed with the authoritative check — no Step-7 repair was required.

> On DEC-01 "pin `DataSchema.ttl`": the authoritative shape the catalogue validated against **is** the
> repo's own `catalogue/mock-data/test-schema.ttl` + `simpl-ontology.ttl` (what `06` registers under the
> name `DataSchema`). It is already in the repo, so nothing further needed pinning.

## Findings — lab vs. upstream drift (NOT the bridge; for whoever maintains the lab)

`catalogue-be` is now at revision `827a2b5`, past what `scripts/06-federated-catalogue.sh` assumes.
To run the gate these had to be worked around manually (the bridge was unaffected):

1. **`catalogue-local.patch` no longer applies** — it targets `GraphRebuilder.java` /
   `GraphRebuilderEndPoint.java`, which have moved/renamed at `827a2b5`. That patch only wires the
   optional `/graph-rebuild` demo; the publish + SHACL path does not need it, but `06` `exit 1`s on the
   failure before building/booting. (Worked around: made that step non-fatal for this run.)
2. **`schemas.resource_type` enum changed** — `06` inserts `'data'`; the enum is now
   `{Infrastructure, Application, Data}` (capitalised). Used `'Data'`.
3. **New `schemas.schema_type` column** (`{RESOURCE, SEARCH}`, nullable) not set by `06`.

Suggested lab fix (separate from this bridge): make `06`'s patch step non-fatal and update the
`DataSchema` INSERT to `resource_type='Data'` (+ optional `schema_type='RESOURCE'`). Not done here —
the task was the LDS bridge, not lab maintenance.
