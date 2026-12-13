# Step 2 — Validate the specs (findings)

**Goal (playbook):** read the frozen input (`01-frozen-input.md`) as a builder would and list where it
is incomplete, ambiguous, contradictory or untestable; turn guidelines into checkable rules. Each
finding has a **severity** and a **question for the spec owner**, to be answered as a decision in
Step 3 (the gate). Nothing is fixed here.

Severity: **BLOCKER** (cannot build/validate until resolved) · **HIGH** (wrong without it) ·
**MED** (quality/fidelity) · **LOW** (cosmetic/trace).

| # | Severity | Finding | Affects | Question for the owner (→ Step 3) |
|---|---|---|---|---|
| **F-01** | **BLOCKER** | The authoritative SHACL shape `DataSchema.ttl` is **not in this repo** (it ships in `sd-tooling-be/data/schemas/`). The repo's `test-schema.ttl` + `simpl-ontology.ttl` are RDFS (domain/range), with **no `sh:minCount`/`sh:in`** — so which target fields are *mandatory* and which are *controlled vocabularies* **cannot be determined offline**. | AC-001, acceptance suite, G-4 | Do we (a) boot `validation-be`/`catalogue-be` from source to validate against the real schema, or (b) extract & pin `DataSchema.ttl` into the repo as a fixture? |
| **F-02** | HIGH | **No reachable LDS** catalogue/Registry/credentials in this environment (G-1). | US-004, harvester | Confirm: build the harvester against a LanguageDCAT-AP **fixture** (real `CatalogRequest` slots in later)? Or is there an endpoint to target? |
| **F-03** | HIGH | **Discovery-only MVP has no broker**, yet CW-005/AC-040 retarget `serviceAccessPoint` to the broker. Without the broker, what does a mirrored SD point at — the **raw LDS connector** (consumer can't cross trust → discovery is real but consumption misleads) or a **placeholder**? | US-003/005, CW-005 | For the MVP, point `serviceAccessPoint` at a placeholder and mark offers "discovery-only", or build the broker now (G-3)? |
| **F-04** | HIGH | **FC retract/withdraw (AC-012)** — the lab path (`06`) only demonstrates `POST`/`GET /self-descriptions`. A delete/revoke API may not exist on the ingest path, so RETRACTED may be unimplementable as stated. | US-002, AC-012, BP-05 | Is SD withdrawal supported? If not, accept "mark retracted in state store + stop re-publishing" as the RETRACTED semantics? |
| **F-05** | MED | **Per-connector DSP `CatalogRequest` may carry less metadata** than the LDS central catalogue (the rich LanguageDCAT-AP lives in the central catalogue web UI; CatalogRequest returns DSP offers + ODRL). Mapping completeness (CW-001..010) could degrade. | US-004, mapping | Accept reduced metadata from CatalogRequest, with the central-catalogue/FCC path as a documented enhancement? |
| **F-06** | MED | **Signing is nominal in the lab** (`catalogue-be` signature verification is off by default; `default-sd.json` carries a canned `JsonWebSignature2020` proof). "Sign as the gateway" (US-001/BP-04) has no real signer here unless `sd-tooling-be`'s VC Issuer is driven. | US-001, GL-006 | For the MVP, is a template/stub proof acceptable (documented stand-in), with the real VC-Issuer signing as a later step? |
| **F-07** | MED | **ODRL → `servicePolicy` is free-string coarsening** (CW-007) into `simpl:access-policy`/`simpl:usage-policy`; no consumer of those strings is verified, and the mapping is lossy and advisory (true enforcement is LDS-side, GL-004). | CW-007, AC-021 | Agree the Simpl-side policy is advisory-only and record the ODRL verbatim in provenance? |
| **F-08** | MED | **Enriched/invented fields to pass SHACL** (CW-009/011: price=0, currency, `billingSchema`/`contractTemplate`/`slaAgreements`). These are misleading unless explicitly marked. | CW-009/011, risk table | Approve fixed "mirrored — see LDS terms" placeholders, and a flag/keyword marking each mirrored offer? |
| **F-09** | MED | **Lossy flattens**: `ms:language` (1..*) → single `simpl:inLanguage` (CW-003); `dcat:keyword`/`ms:lrType`/`it6:*` dropped (CW-010). | CW-003/010 | Confirm the drop set, and that dropped fields are preserved in `simpl:description`/provenance (AC-004)? |
| **F-10** | LOW | **Deterministic `@id`** (AC-003) — the template uses a random `did:web:…:DataOffering:<rand>`; a stable scheme from the LDS offer id is needed. | AC-003 | Approve `did:web:<gateway-domain>:DataOffering:<hash(ldsOfferId)>`? |
| **F-11** | LOW | **Test-environment contract undefined** (playbook step 3 requires it): identity provider, test users/roles, ports for the LDS side (the Simpl side is fixed by the lab). | step 3, step 4 | Reuse the lab's ports/identity; define LDS-side fixture ports here? |
| **F-12** | HIGH | **Governance sign-off (G-5)** to republish LDS offers under the gateway signature is an organisational prerequisite, not code. | scope, trust | Accept as a stated assumption ("pilot/lab only; not for production republication without dual sign-off")? |

## Cross-suite sanity (playbook step 4 preview)
The acceptance suite (step 4) will need a **visible** part (SD generation + SHACL + sync state machine,
runnable by the code writer) and a **hidden** part (FC publish/search/ retract + provenance assertions)
so a repair loop cannot overfit. F-01/F-03/F-04 must be decided first, since they determine what the
hidden suite can even assert.

## Summary for the gate
- **Must decide before any code:** F-01 (how to validate), F-02 (source), F-03 (MVP scope / broker), F-04 (retract semantics), F-12 (governance assumption).
- **Decide before the suite:** F-05..F-11.
- All map onto the open gaps G-1..G-5 in `01-frozen-input.md §7`.
