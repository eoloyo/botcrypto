# Step 11 — Deploy and keep it regenerable (result)

Run 2026-12-13 (~16:19 CET / 15:19 UTC), in-lab only. The user chose to run Step 11 ahead of Step 9
(security) and Step 10 (human review); those remain outstanding.

## Scope / outward target
The bridge is stdlib Python (no container image), so there is nothing to push to a registry or
cluster. The only "deploy" target is the **local lab `catalogue-be` on :8081** in this ephemeral
container — **not** the real EU Simpl Federated Catalogue. No outward or hard-to-reverse action:
no registry, remote cluster, external catalogue, release/tag, or PR. (Publishing to the real external
catalogue would require governance sign-off per DEC-05/12 and explicit authorisation — out of scope.)

## Configuration contract (what a deployment pins)
| Item | Value |
|---|---|
| Catalogue ingest | `POST`/`GET {CATALOGUE_URL}/self-descriptions` (lab: `http://127.0.0.1:8081`) |
| Schema | named `DataSchema`, version `21`, resource_type `Data` (SHACL = `simpl#` ontology + `test-schema.ttl`) |
| Broker serviceAccessPoint | `LDS_BROKER_DSP_URL` (default `http://localhost:18900/protocol`) |
| Gateway identity | `LDS_GATEWAY_DOMAIN` (default `lds-bridge.example.eu`) → deterministic `did:web:…:DataOffering:<base32(sha256(ldsOfferId))>` |
| Source | `FixtureSource` (lab) / `DspCatalogRequestSource` seam (real LDS) |

## Regenerability — the spec-factory principle
A change starts in a spec/decision, then regenerate → gate → judge. The specs, decisions and tests
are the committed assets; the SDs and the running mirror are regenerable output.

`deploy/regenerate.sh [CATALOGUE_URL] [GIT_REF]` proves it from the **committed** tree:

1. clean checkout (`git archive HEAD simpl-open-lab`) → `plan`
2. **determinism:** two regenerations are byte-identical (deterministic `@id` + mapping; no timestamps in the SD body)
3. **stable published contract (idempotent deploy):** new SDs → `201`, unchanged → `409 "already exists"`; `totalCount` does not grow on re-run

## Evidence (this run)
```
2. regenerate twice           -> DETERMINISTIC: two regenerations are byte-identical
   (also verified identical to the Step-6 working-tree output)
3. idempotent (re)deploy to :8081
   lds-corpus-eurlex-de.json      -> 409 already exists (idempotent)
   lds-corpus-europarl-en-fr.json -> 409 already exists (idempotent)
   lds-mlmodel-ner-multi.json     -> 409 already exists (idempotent)
   totalCount: 4 -> 4 (stable)
```

**Verdict: PASS (in-lab).** Deterministic rebuild from committed spec+code; idempotent deploy with a
stable published contract. Migration/versioned-API stability across regenerations holds because `@id`
and SD content are deterministic and the catalogue rejects duplicates.

## Not done (intentional / out of scope)
- Real external-catalogue deployment (needs governance sign-off + explicit OK).
- Step 9 (security scans) and Step 10 (human review by risk) still outstanding.
