# LDS → Simpl-Open catalogue bridge

Mirror European **Language Data Space (LDS)** offers into a **Simpl-Open** data space as signed
`simpl:DataOffering` self-descriptions (discovery), and broker cross-trust **consumption** of them —
without changing either platform's core. Built by running the spec-factory process (`spec/`) against
the HLD/LLD design; the DestinE bridge (`../destine/`) is the structural precedent.

```bash
cd simpl-open-lab/scripts
./19-lds-catalogue.sh        # A: acceptance suite · B: discovery (SDs) · C: brokered consumption · D: publish to FC (if up)
```

Steps A–C need no Simpl build (a LanguageDCAT-AP fixture + a mock LDS connector). Step D publishes to
the lab Federated Catalogue if `./06-federated-catalogue.sh` is already up; otherwise it is the
Step-6 build gate (real SHACL via `validation-be` + real FC publish).

> **Verified run (Step 6, this session):** against a freshly built `catalogue-be` on :8081 (real SHACL
> + quality scoring, `DataSchema` registered), all three mirrored SDs published — `POST
> /self-descriptions` → **201**, `status: active`, quality classification **A** — and `totalCount` rose
> 1 → 4 (control + 3 mirrored). Evidence and the lab-drift workarounds: `spec/06-build-gate.md`.

## What runs

| Piece | Role |
|---|---|
| `lds_bridge.py` | `plan`/`sync` harvest LanguageDCAT-AP offers (fixture; DSP `CatalogRequest` seam), map → `simpl:DataOffering`, validate, reconcile, write SDs + state + a provenance sidecar; `register` creates the EDC asset/policy/contract-definition per offer; `publish` posts SDs to the FC |
| `lds_broker.py` | the dual-homed broker: a Simpl consumer negotiates in Simpl trust; the broker re-negotiates in LDS **as an LDS member** (mock here; real EDC behind `EdcLdsConnector`) and relays the EDR/data |
| `fixtures/lds-offers.json` | sample LanguageDCAT-AP offers (2 × `CORPUS`, 1 × `MLMODEL`) standing in for the LDS catalogue |
| `tests/` | the acceptance suite — **visible** (offline, for the repair loop) + **hidden** (judge only); see `tests/MANIFEST.md` |
| `spec/` | frozen input → findings → decisions (the assets; the code is regenerable) |

## Record types

`CORPUS` is fully mapped. `LCR` / `MLMODEL` / `TOOLSERVICE` go through the same crosswalk; their
linguistic/AI-card terms (`ms:*`, `it6:*`) have no `simpl:DataOffering` target and are preserved in
the provenance sidecar, not lost (see the crosswalk CW-010 in `spec/01-frozen-input.md`).

## The crosswalk, in one line

LanguageDCAT-AP is richer on resource semantics (language, resource type, model card); Simpl is richer
on commercial/contract (price, billing, SLA). The mapping is **lossy both ways**: it drops the
LT/AI layer into provenance and invents commercial defaults (price 0, "mirrored" marking) to satisfy
Simpl's SHACL — every such choice is a recorded decision (`spec/03-decisions.md`).

## Stand-ins, and what is not proven (lab only)

- **No real LDS.** Offers come from a fixture; the documented primary harvest mechanism (per-connector
  DSP `CatalogRequest`, connectors from the LDS Registry) is a seam (`DspCatalogRequestSource`), not wired.
- **No real cross-trust consumption.** The broker's LDS side is a mock; a real Eclipse EDC connector
  slots into `EdcLdsConnector` behind the same seam. Session correlation + EDR relay are real; the
  trust crossing is simulated.
- **Signing is nominal.** The SD carries a template proof; the real `sd-tooling-be` VC-Issuer signature
  is a later step. `catalogue-be` signature verification is off by default in the lab anyway.
- **SHACL offline is structural.** The authoritative check against `DataSchema.ttl` runs via
  `validation-be` at the Step-6 build gate.
- **Governance.** Republishing LDS offers under the gateway signature needs LDS + Simpl dual sign-off —
  an organisational prerequisite, assumed out of scope here.

## Next steps

1. **Step 6 build gate:** stand up `validation-be` + `catalogue-be` (`06`), run `publish`, confirm
   SHACL `A` and `totalCount` rises; probe for an FC withdraw endpoint (DEC-04).
2. Wire a real per-connector DSP `CatalogRequest` into `DspCatalogRequestSource` against a reachable LDS.
3. Wire a real Eclipse EDC connector into `EdcLdsConnector`; exercise true cross-trust negotiation.
4. Real VC-Issuer signing via `sd-tooling-be`; extend the `LCR`/`MLMODEL`/`TOOLSERVICE` mappings.
