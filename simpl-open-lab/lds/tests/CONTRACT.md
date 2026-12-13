# Acceptance-suite contract (isolation boundary)

Step 4 of the playbook: the acceptance suite is written **from the specs/decisions**
(`../spec/01-frozen-input.md`, `../spec/03-decisions.md`), not from the implementation. This file
pins the interface the suite assumes, so the code (Step 5) is written **to** it. Traceability ids
(US/AC/CW/DEC) are in the spec.

## `lds_bridge` (module, `../lds_bridge.py`)

- `sd_id(lds_offer_id: str, gateway_domain: str) -> str` — deterministic `did:web:<domain>:DataOffering:<token>` (AC-003, DEC-10).
- `raw_hash(raw_offer: dict) -> str` — stable hash over the canonicalised offer, excluding any `rawHash` key (AC-032).
- `map_offer(raw: dict, gateway: dict, broker_dsp_url: str) -> dict` — LanguageDCAT-AP `edc:Asset` → `simpl:DataOffering` SD (VC dict), applying CW-001..011. `gateway` = `{"domain","participant","contact"}`.
- `validate_sd(sd: dict, mode: str = "structural") -> tuple[bool, list[str]]` — offline structural check (DEC-01); `mode="validation-be"` posts to `validation-be` (step 6).
- `class Source` (ABC) with `fetch() -> list[dict]`; `class FixtureSource(path, types=None)`; `class DspCatalogRequestSource(registry_url=None, connector_urls=None)` — seam, `fetch()`/`catalog_request()` raise `NotImplementedError` (OP-110, DEC-02).
- `class StateStore(path)` — `get(id)`, `upsert(record)`, `all()`, `save()`; record per DC-003.
- `reconcile(source, state, out_dir, publisher=None, gateway=..., broker_dsp_url=...) -> dict` — the sync state machine (AC-010..014, DEC-04). Returns counts `{new,changed,skipped,retracted,deadletter,published}`. Writes SDs to `<out>/self-descriptions/`, raw+sidecar to `<out>/offers.json`, failures to `<out>/dead-letter/`.
- `plan(out_dir, source, gateway=..., broker_dsp_url=...) -> dict` — reconcile with `publisher=None`.
- A `publisher` object exposes `publish(sd) -> None` and optionally `withdraw(sd_id) -> bool`.

Raw offer shape (from a `Source`): `{assetId, lrType, sourceConnectorDspUrl, properties, policy, dataAddress[, rawHash]}`.

## `lds_broker` (module, `../lds_broker.py`)

- `class LdsConnector` (ABC): `catalog()`, `negotiate(asset_id, policy=None)`, `transfer(agreement_id)`, `fetch_data(edr)`.
- `class MockLdsConnector(fixture_path, fail=False)` — canned catalog/negotiate/transfer/EDR/data; `fail=True` makes the LDS side raise (AC-043).
- `class EdcLdsConnector(mgmt_url, dsp_url)` — seam; methods raise `NotImplementedError` (real EDC client slots in, DEC-03).
- `class BrokerError(Exception)`.
- `class Broker(lds_connector, state=None)`:
  - `negotiate(request: dict) -> dict` — `request` = `{assetId, consumerId, policy?}`. Verifies Simpl-side (advisory, DEC-07), opens an LDS negotiation **as the LDS member**, correlates ids, returns `{simplNegotiationId, ldsNegotiationId, simplAgreementId}`. LDS failure → `BrokerError` (surfaced, not hung — AC-043).
  - `transfer(simpl_agreement_id: str) -> dict` — LDS transfer → EDR → relay; returns `{transferId, edr, data}`; records `transferId` (AC-041/042).
  - `correlation(simpl_negotiation_id) -> dict` — the stored `{simplNegotiationId, ldsNegotiationId, transferId}` (AC-042).

## Running

- **Visible** (code writer may run; offline): `python3 -m unittest discover -s tests/visible -t .` from `simpl-open-lab/lds/`.
- **Hidden** (judge only, Step 8; some need the stack): `tests/hidden/`. Never shown to the code writer during the repair loop.
- Fingerprint the visible suite before/after any repair: `python3 tests/fingerprint.py` (playbook step 7).
