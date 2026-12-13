# Step 1 — Freeze the input

**Goal of this step (playbook):** collect every requirement source at a pinned version; give every
story, criterion, operation and data class a stable id; make the input set reproducible.

**Check:** the input set is reproducible (same commit, same ids). ✅ — see §0.

This document is the frozen *what*. Nothing here is implementation; it is the pinned definition the
later steps (findings → decisions → acceptance suite → code → gate → judge) all trace back to.

---

## 0. Pinned sources (reproducibility)

| Input | Pin | Where |
|---|---|---|
| This repo / branch | commit `c1859bf`, branch `claude/determined-dijkstra-5uhahi` | `botcrypto` |
| Simpl target schema (SHACL) | `DataSchema` as shipped | `simpl-open-lab/catalogue/mock-data/test-schema.ttl` |
| Simpl ontology | `simpl#` ns, `owl:versionInfo "22.04"` | `simpl-open-lab/catalogue/mock-data/simpl-ontology.ttl` |
| Simpl SD template (`simpl:DataOffering`) | as shipped | `simpl-open-lab/catalogue/mock-data/default-sd.json` |
| Publish path (lab) | scripts `06` (direct ingest), `07` (provider-agent Tier-2) | `simpl-open-lab/scripts/` |
| In-repo bridge precedent | `destine_bridge.py` (`plan`/`register`), `16-destine-eosc.sh`, `destine/README.md` | `simpl-open-lab/destine/` |
| Simpl-Open platform | **4.1** | HLD artifact + `simpl-open-lab/README.md` |
| LDS metadata model | **LanguageDCAT-AP 0.9.5** (ns `dcatlds: http://w3id.org/lang-dcat-ap/`) | HLD artifact + parent design context |
| LDS platform | **v4.0.0**, Eclipse **EDC v0.14**, DSP + ODRL | HLD artifact + parent design context |
| Design reference (HLD/LLD) | artifact `U2A3ps63PWwRjnCKMe3aF3`, version read 2026-12-13 | claude.ai |

> **Grounding note (feeds Step 2).** The HLD crosswalk names Simpl fields such as
> `generalServiceProperties.title/.keywords/.language`. The **actual** shipped `simpl:DataOffering`
> (`default-sd.json`) uses `simpl:name`, `simpl:description`, `simpl:inLanguage`, `simpl:offeringType`,
> `simpl:serviceAccessPoint` and has **no** `keywords` field. This doc freezes the **real** schema as
> the target (§4); the HLD↔schema discrepancies are logged as Step-2 findings, not resolved here.

---

## 1. Scope (frozen)

**In scope.** One-directional **mirror for discovery** (republish LDS offers into the Simpl XFSC
Federated Catalogue as signed `simpl:DataOffering` self-descriptions, kept in sync) and a **broker
for consumption** (brokered EDC/DSP negotiation + transfer across the trust boundary).

**Out of scope.** Changing LDS or Simpl core components; two-way sync (Simpl→LDS); pricing/billing
semantics; preserving full LanguageDCAT-AP linguistic/AI richness inside Simpl; obtaining the
cross-governance legal sign-off (organisational prerequisite, not code).

**Central design decision (frozen):** *mirror for discovery, broker for consumption* — Simpl's
catalogue stores only signed, trust-framework-compliant SDs and has no external-harvest capability,
so LDS offers must be **republished** (not pointed to), and consumption needs a **dual-homed broker**
because the data + ODRL policy live in LDS's trust framework.

---

## 2. User stories & acceptance criteria

Acceptance criteria are written to be **executable** (a scenario can assert them). `[MVP]` marks the
discovery-plane minimum (HLD phase 2); `[P4]` marks the consumption/broker plane (HLD phase 4).

### US-001 `[MVP]` — Mirror an LDS offer into Simpl as a signed SD
As the **gateway**, I harvest an LDS offer and publish it to the Simpl FC so Simpl agents can find it.
- **AC-001** Given a LanguageDCAT-AP `edc:Asset` (type `CORPUS`), when the gateway runs discovery, a
  `simpl:DataOffering` SD is produced that **passes SHACL validation** against `DataSchema` (via
  `validation-be`).
- **AC-002** The published SD appears in the FC: `GET /self-descriptions` `totalCount` increases by 1
  and the record is `active`.
- **AC-003** The SD's `@id` is deterministic for a given LDS offer id (stable across re-runs).
- **AC-004** The SD carries provenance: the original LDS offer id + source connector DSP URL are
  retained (so the mirror is honestly attributable).

### US-002 `[MVP]` — Keep the mirror in sync
As the **gateway**, I reconcile so Simpl reflects LDS adds/changes/retractions.
- **AC-010** An unchanged offer (same `rawHash`) is **skipped** (no duplicate SD, no re-publish).
- **AC-011** A changed offer (`rawHash` differs) is **re-published** as a new version of the same SD.
- **AC-012** An offer absent from LDS is **retracted/withdrawn** from the FC.
- **AC-013** The per-offer state follows `NEW → PUBLISHED → (CHANGED → REPUBLISHED) → RETRACTED`,
  persisted in the state store.
- **AC-014** An offer that fails validation goes to a **dead-letter** record with a reason; it is
  **never silently dropped**, and one bad offer does not abort the sweep.

### US-003 `[MVP]` — A Simpl agent discovers mirrored LDS offers
As an **onboarded Simpl consumer**, I search the catalogue and see LDS offers like any native offer.
- **AC-020** A catalogue query that matches a mirrored offer returns it (indexed by `xfsc-advsearch`),
  with no per-agent work beyond normal Simpl onboarding.
- **AC-021** The result exposes a DSP `serviceAccessPoint` the consumer can act on (see US-005).

### US-004 `[MVP]` — Harvest from LDS by the documented mechanism
As the **gateway**, I read LDS offers via the one documented programmatic surface.
- **AC-030** The harvester's **primary** path is **per-connector DSP `CatalogRequest`**, with
  connectors enumerated from the LDS Registry.
- **AC-031** The single federated **FCC bulk pull** (`POST /api/management/v{4,5}/.../catalogs/request`)
  is used **only if** the LDS operator exposes an FCC endpoint (treated as an optional optimisation,
  not assumed).
- **AC-032** Harvest is idempotent: `rawHash` over the canonicalised offer gates all downstream work.

### US-005 `[P4]` — Consume a mirrored offer through the broker
As a **Simpl consumer**, I negotiate and receive LDS data without crossing the trust boundary myself.
- **AC-040** Each mirrored SD advertises the **broker** as its connector/`serviceAccessPoint` (not the
  raw LDS connector), so negotiation happens inside Simpl trust.
- **AC-041** On a Simpl-side agreement, the broker opens a matching DSP negotiation **as an LDS member**,
  obtains the LDS agreement + transfer, and relays the EDR/data back to the Simpl consumer.
- **AC-042** The two sessions are correlated in the state store
  (`simplNegotiationId ↔ ldsNegotiationId ↔ transferId`).
- **AC-043** An LDS-side failure surfaces a DSP error to the Simpl consumer (no hang).

### US-006 `[MVP]` — Operability
As an **operator**, I can see what the bridge did and recover from partial failures.
- **AC-050** Metrics exist for offers harvested / mapped / rejected / published (+ broker sessions for P4).
- **AC-051** LDS unreachable ⇒ the sweep is skipped and last-known SDs are kept (no mass retraction).
- **AC-052** Publish is exactly-once with the state store as source of truth (re-run is safe).

---

## 3. Interface operations (the bridge's surface + its external dependencies)

### Bridge operations (to build) — mirror the `destine_bridge.py` CLI shape
- **OP-001** `plan <out-dir>` — harvest LDS offers → write `offers.json` + one `simpl:DataOffering` SD
  per offer (no running stack required).
- **OP-002** `register <out-dir> <mgmt-url>` — create the EDC asset / policy / contract-definition per
  offer on the (broker/provider) connector Management API.
- **OP-003** `publish <out-dir> <catalogue-url>` — publish each SD to the FC (`createSelfDescription`
  path; lab `06`/`07`).
- **OP-004** `sync <out-dir>` — reconcile against the state store (NEW/CHANGED/RETRACTED).

### External dependencies (consume; do not modify)
- **OP-100** Simpl FC ingest — `POST /self-descriptions`, `GET /self-descriptions` (`catalogue-be` :8081, lab `06`).
- **OP-101** Simpl provider-agent publish — `sd-tooling-be` → `FederatedCatalogueTier2Client.createSelfDescription`
  → tier-2 gateway → `fc-service` (lab `07`).
- **OP-102** Simpl SHACL validation — `validation-be` :8083 against `DataSchema`.
- **OP-103** Simpl search — `xfsc-advsearch-be`.
- **OP-104** EDC connector Management API — `/assets`, `/policydefinitions`, `/contractdefinitions`
  (`x-api-key`), as `destine_bridge.register` uses.
- **OP-110** LDS harvest — per-connector DSP `CatalogRequest`; LDS Registry (connector enumeration);
  optional FCC bulk `POST /api/management/v{4,5}/…/catalogs/request`.
- **OP-111** LDS consumption (broker, P4) — DSP contract negotiation + transfer against the LDS connector.

---

## 4. Data model (frozen)

### DC-001 — Source: LanguageDCAT-AP `edc:Asset` (LDS)
`edc:Asset` = `edc:properties` (LanguageDCAT-AP metadata) + `edc:policy` (`odrl:Set`) + `edc:dataAddress`.
Namespaces: `dcatlds:`, `dct:`, `dcat:`, `odrl:`, `edc:`, META-SHARE `ms:`, AI-model-card `it6:`.
Record types: `CORPUS`, `LCR`, `MLMODEL`, `TOOLSERVICE` (`ms:lrType`). Fields in play: `dct:title`,
`dct:description`, `dcat:keyword` (1..*), `ms:language` (1..*), `dcat:distribution` / `dcatlds:format`
/ `ms:mediaType`, `dct:license`, `edc:dataAddress`, `edc:policy`, and the `it6:*` AI-card terms.

### DC-002 — Target: `simpl:DataOffering` (Simpl) — **as actually shipped** in `default-sd.json`
A W3C Verifiable Credential whose `credentialSubject` (`rdf:type simpl:DataOffering`, `@id`
`did:web:…:DataOffering:<id>`, `dct:conformsTo` → `DataSchema`) contains:

| Node | Fields (shipped) |
|---|---|
| `simpl:generalServiceProperties` | `simpl:name`, `simpl:description`, `simpl:inLanguage`, `simpl:offeringType` (`"data"`), `simpl:serviceAccessPoint` {`@type` `xsd:anyURI`, `@value`} |
| `simpl:dataProperties` | `simpl:format` |
| `simpl:offeringPrice` | `simpl:currency`, `simpl:license` (anyURI), `simpl:price` (decimal), `simpl:priceType` |
| `simpl:providerInformation` | `simpl:contact`, `simpl:providedBy`, `simpl:signature` |
| `simpl:servicePolicy` | `simpl:access-policy`, `simpl:usage-policy` |
| `simpl:billingSchema` / `simpl:contractTemplate` / `simpl:slaAgreements` | `…Document`, `…HashAlg`, `…HashValue`, `…URL` |

### DC-003 — State store record (bridge-owned)
`{ ldsOfferId, simplSdId, rawHash, sdHash, version, status, sourceConnectorDspUrl, lrType,
simplNegotiationId?, ldsNegotiationId?, transferId? }`.

### Crosswalk (LanguageDCAT-AP → `simpl:DataOffering`) — against the **real** target fields
- **CW-001** `dct:title` → `generalServiceProperties.simpl:name` (pick language tag → string).
- **CW-002** `dct:description` (+ provenance suffix per AC-004) → `generalServiceProperties.simpl:description`.
- **CW-003** `ms:language` (1..*) → `generalServiceProperties.simpl:inLanguage` (URI→code; flatten to one — **lossy**).
- **CW-004** fixed `generalServiceProperties.simpl:offeringType` = `"data"`.
- **CW-005** broker/provider DSP URL → `generalServiceProperties.simpl:serviceAccessPoint` (**retarget to broker**, AC-040).
- **CW-006** `dcatlds:format` / `ms:mediaType` → `dataProperties.simpl:format` (flatten + transcode).
- **CW-007** `edc:policy` (`odrl:Set`) → `servicePolicy.simpl:access-policy` / `simpl:usage-policy` (ODRL → coarse strings — **lossy**).
- **CW-008** *enriched* `providerInformation.simpl:providedBy`/`simpl:signature` = gateway identity + signature; `simpl:contact` = gateway contact.
- **CW-009** *enriched* `offeringPrice`: `simpl:price` = `0`, `simpl:priceType` = e.g. `"mirrored"`, `simpl:license` from `dct:license`, `simpl:currency` default.
- **CW-010** *dropped* `dcat:keyword`, `ms:lrType`, language varieties, `it6:*` — no shipped Simpl target field; carry into `simpl:description` / a provenance note (AC-004). **Record every dropped field.**
- **CW-011** `billingSchema` / `contractTemplate` / `slaAgreements` — no LDS source; fill from a fixed "mirrored, see LDS terms" template to satisfy SHACL.

> **Lossy both ways.** LanguageDCAT-AP is richer on resource semantics (language, resource type, AI
> model card); Simpl is richer on commercial/contract (price, billing, SLA). The mapping deliberately
> discards on one side and invents defaults on the other — every such choice is a Step-3 decision.

---

## 5. Business process (frozen)

- **BP-01** Harvest: read LDS offers (OP-110); emit raw offer `{assetId, edc:properties, odrl:Set,
  edc:dataAddress, sourceConnectorDspUrl, lrType, rawHash}`; skip unchanged `rawHash`.
- **BP-02** Map + enrich: DC-001 → DC-002 via CW-001…011.
- **BP-03** Validate: SHACL against `DataSchema` (OP-102) until clean; failures → dead-letter (AC-014).
- **BP-04** Sign + publish: sign as the gateway participant; publish via OP-003/OP-101; record state (DC-003).
- **BP-05** Sync/reconcile: diff vs state store; add/update/retract (AC-010…013); incremental sweep on a
  cron, full reconcile periodically.
- **BP-06** Search: onboarded Simpl agent queries FC (OP-103) and sees mirrored offers (US-003).
- **BP-07** `[P4]` Broker consumption: Simpl consumer negotiates with the broker (Simpl trust) → broker
  re-negotiates in LDS as an LDS member → EDR/data relayed back (US-005).

---

## 6. Guidelines turned into checks

- **GL-001 (security)** OWASP Top 10 + OWASP API Top 10 as checks on the bridge; no 5xx on malformed
  input; no ReDoS in parsers (per the security findings in `spec-factory-runs/COMPARISON.md`).
- **GL-002 (secrets)** No secrets in code/prompts/commits; gateway keys in a vault; credentials only via
  the secure form / proxy injection (project CLAUDE.md + handover standing rules).
- **GL-003 (no connector access to the egress proxy)** Never give Docker containers the egress proxy
  (handover standing rule; safety rule — do not work around).
- **GL-004 (trust isolation)** No credential of one framework ever leaks into the other; Simpl-side policy
  is advisory, the LDS-side policy is authoritative (enforced at the LDS connector during brokering).
- **GL-005 (lab conventions — mirror `destine/`)** stdlib Python; `plan`/`register`(/`publish`/`sync`) CLI;
  SD built from the shipped template; **reuse the connector's `ConsumptionConstraintFunction`** for ABAC —
  **no connector code changes**; numbered `scripts/NN-lds-*.sh` pilot; a README with offers/cases/stand-ins/next-steps.
- **GL-006 (provenance/honesty)** The gateway signature asserts *"this offer exists in LDS"*, not
  authorship; true LDS provider provenance is carried in the SD (AC-004).
- **GL-007 (DSP compatibility)** Pin + capability-check DSP version per LDS connector before brokering (P4).

---

## 7. Open gaps carried into Step 2 (findings) → Step 3 (decisions gate)

These are **not** decided here; they are the known gaps the next steps must resolve. Listed so the
freeze is honest about what is unresolved.

- **G-1 LDS endpoint vs fixture.** No reachable LDS catalogue/Registry/credentials are known in this
  environment. Harvester must be built against a **LanguageDCAT-AP fixture** unless a real endpoint is
  provided — structured so OP-110 (real `CatalogRequest`) slots in. (Mirrors how `destine/` used a
  public STAC API + Eurostat stand-ins.)
- **G-2 HLD ↔ shipped-schema crosswalk discrepancies.** HLD field names vs the real `default-sd.json`
  fields (§0 note, §4 CW-*).
- **G-3 MVP breadth.** Discovery plane for `CORPUS` first (HLD phase 2) vs. also the Broker Connector (P4)
  now.
- **G-4 How far to run (test-environment contract).** `plan`-only SD generation + SHACL check, vs. full
  built Simpl stack end-to-end (heavy; container restarts ~hourly here). Per playbook step 3 the test
  env contract (identity provider, test users/roles, ports) is itself a decision.
- **G-5 Governance.** Dual sign-off to republish LDS offers under a gateway signature is an organisational
  prerequisite, out of code scope — must be named as an accepted assumption.
