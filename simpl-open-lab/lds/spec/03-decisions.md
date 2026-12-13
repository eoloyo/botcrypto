# Step 3 — Decisions, and the gate

**Goal (playbook):** for every finding the specs leave open, record one decision — what the specs say,
what will be built, the open question. Fix the test-environment contract in decisions too. **Gate:**
every blocker has a decision; a human approves them.

**Gate status: PASSED.** Decisions below were approved by the user (relayed via the orchestrating
session, 2026-12-13 ~14:39 CET / 13:39 UTC). This is the human review the process centres on.

## Decisions on the Step-2 findings

| Dec | From | Decision | Consequence for build |
|---|---|---|---|
| **DEC-01** | F-01 | Pin a copy of the authoritative SHACL `DataSchema.ttl` into the repo as a fixture **and** verify by booting `validation-be` at the Step-6 build gate. Offline (visible suite) uses a structural validator over the fields/shape known from `default-sd.json` + `simpl-ontology.ttl`; `validation-be` is the authority at step 6. | `lds/fixtures/schema/` holds the pinned shape (fetched when the Step-6 stack is set up); `validate_sd()` has an offline structural mode + a `validation-be` mode. |
| **DEC-02** | F-02 | Build the harvester against a **LanguageDCAT-AP fixture** (sample `CORPUS` + `MLMODEL`). Structure it behind a `Source` seam so a real **per-connector DSP `CatalogRequest`** client slots in with no mapper change. No real LDS endpoint available. | `Source` interface: `FixtureSource` (built) + `DspCatalogRequestSource` (seam/skeleton, OP-110). |
| **DEC-03** | F-03 (**override**) | Build **both** planes in this pass: discovery (`CORPUS` first; stubs for `LCR`/`MLMODEL`/`TOOLSERVICE`) **and** the Broker Connector / cross-trust consumption (HLD Phase 4). Since the source is a fixture and no real LDS/EDC trust anchor is reachable, the consumption side cannot do real cross-trust negotiation — build it fully behind an `LdsConnector` seam (same pattern as the harvester), exercise it against a mock LDS connector as far as is meaningful. `serviceAccessPoint` is **real**, pointing at the broker. | `lds_broker.py` broker service + `LdsConnector` seam (`MockLdsConnector` built; real EDC client slots in). CW-005 retargets to the broker DSP URL. |
| **DEC-04** | F-04 | `RETRACTED` = mark in the state store + stop re-publishing; additionally withdraw via the FC API **only if** such an endpoint exists on the ingest path (checked at step 6). | `sync` sets `status=RETRACTED`; AC-012 satisfied by state + stop-republish; optional withdraw probe. |
| **DEC-05** | F-12 | **Lab/pilot only.** No production republication of LDS offers under the gateway signature without LDS + Simpl dual governance sign-off. Carried as a stated assumption in the README and in each SD's provenance. | README "stand-ins / not proven"; provenance note per SD (AC-004). |

## Derived decisions (mapping & operability — from F-05..F-11)

| Dec | From | Decision |
|---|---|---|
| **DEC-06** | F-06 | MVP signing is a documented **stand-in**: the SD carries a template proof; the real `sd-tooling-be` VC-Issuer path is a named later step. `providerInformation.simpl:signature`/`providedBy` = gateway identity. |
| **DEC-07** | F-07 | Simpl-side `servicePolicy` is **advisory**; the ODRL `odrl:Set` is coarsened to `simpl:access-policy`/`simpl:usage-policy` strings **and** the raw ODRL is preserved in provenance. True enforcement is LDS-side at the broker. |
| **DEC-08** | F-08 | Enriched fields are explicit: `offeringPrice.simpl:price="0"`, `simpl:priceType="mirrored"`, `simpl:currency="EUR"`; `billingSchema`/`contractTemplate`/`slaAgreements` use a fixed "mirrored — see LDS terms" template. Every mirrored offer is marked (keyword/description). |
| **DEC-09** | F-09 | `ms:language` → single `simpl:inLanguage` = first/primary language; the full list + `dcat:keyword` + `ms:lrType` + `it6:*` are preserved in `simpl:description` provenance tail. |
| **DEC-10** | F-10 | SD `@id` = `did:web:<GATEWAY_DOMAIN>:DataOffering:<base32(sha256(ldsOfferId))[:32]>` — deterministic per LDS offer (AC-003). Default `GATEWAY_DOMAIN=lds-bridge.example.eu`. |

## Test-environment contract (playbook step 3 requirement)

- **Simpl side** — reuse the lab: `catalogue-be` :8081 (`POST`/`GET /self-descriptions`), `validation-be`
  :8083, EDC connector Management API (`x-api-key: password`), connector DSP `…/protocol`.
- **Broker** — `lds_broker.py` on **:18900** (HTTP control) advertised as the SD `serviceAccessPoint`
  `http://localhost:18900/protocol`.
- **Mock LDS** — `MockLdsConnector` fixture connector on **:18910** (`…/protocol`, catalog + negotiate +
  transfer), returning canned LanguageDCAT-AP offers + a canned EDR/data.
- **Identity** — the lab's dev identity mock / `ConsumptionConstraintFunction` for ABAC; the gateway
  participant identity is a lab stand-in (DEC-06). No real EU Login / Tier-2 mTLS in this pass.
- **Record types** — `CORPUS` full; `LCR`/`MLMODEL`/`TOOLSERVICE` mapping stubs.

## Open questions deferred to later steps (not blockers)
- Exact authoritative `DataSchema.ttl` mandatory-field/enum set — resolved when the Step-6 stack is
  cloned/booted (DEC-01).
- Whether the FC ingest path exposes a withdraw/delete endpoint (DEC-04) — probed at step 6.
- Real DSP version compatibility per LDS connector (GL-007) — relevant only once a real LDS connector
  replaces the mock.

**→ Proceed to Step 4 (acceptance suite, visible/hidden split), then Step 5 (code).**
