# Acceptance suite — manifest (Step 4)

Executable definition of done for the LDS→Simpl bridge, written from the specs/decisions and
isolated from the implementation (`CONTRACT.md` is the boundary). Split per playbook step 4: a
**visible** part the code writer may run during the repair loop, and a **hidden** part that only the
judge runs (step 8), so a repair loop cannot overfit.

## Visible (`tests/visible/`) — offline, no stack
Run: from `simpl-open-lab/lds/`, `python3 -m unittest discover -s tests/visible -t .`

| File | Covers |
|---|---|
| `test_harvest.py` | harvester + `rawHash` idempotency; the DSP `CatalogRequest` seam (US-004, AC-032, DEC-02) |
| `test_mapping.py` | the full LanguageDCAT-AP→`simpl:DataOffering` crosswalk CW-001..011, deterministic id (AC-003) |
| `test_validate.py` | offline structural validation + rejection of malformed SDs (AC-001 offline, DEC-01) |
| `test_sync.py` | state machine NEW→PUBLISHED→CHANGED→REPUBLISHED→RETRACTED, dead-letter (AC-010..014, DEC-04) |

## Hidden (`tests/hidden/`) — judge only (step 8); never shown during repair
| File | Covers | Offline double / real at |
|---|---|---|
| `test_publish_fc.py` | publish → totalCount↑, active, searchable id (AC-002/020) | in-memory FC double / real `catalogue-be` at step 8 |
| `test_broker_consumption.py` | brokered two-session negotiation + EDR relay + failure surfacing (AC-040..043) | `MockLdsConnector` / real EDC connector behind the seam |
| `test_provenance.py` | nothing dropped is lost; raw ODRL + dropped fields in sidecar; mirrored marking (AC-004, DEC-05/07/08) | offline (fixture) |

The real-stack assertions (a running `catalogue-be` / `validation-be` / `xfsc-advsearch`, and a real
EDC trust anchor) are deferred to the **Step-6 build gate** and **Step-8 judge** per DEC-01/02/03,
because no real LDS/EDC endpoint is reachable in this environment.

## Fingerprint (playbook step 7)
`python3 tests/fingerprint.py` prints a hash over the visible suite. Record it before a repair round
and reject the round if it changed (the code writer must fix the application, never the tests).
