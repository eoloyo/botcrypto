# LDS → Simpl-Open catalogue integration — spec factory

Building the **LDS (European Language Data Space) → Simpl-Open** bridge by running Barry Nauta's
**spec-factory process** (the playbook in `spec-factory-runs/HANDOVER.md`, Part 2) against this task.

> Principle (Barry's): **the specs, decisions and tests are the assets; the code is disposable and
> regenerated.** Every step has an input, an output, and a check a machine can run. Do not move on
> while a check fails.

The **what** (domain/design) is the HLD/LLD reference: *LDS–Simpl Catalogue Bridge*
(claude.ai artifact `U2A3ps63PWwRjnCKMe3aF3`) and the in-repo precedent `simpl-open-lab/destine/`.
The **how** (process) is the 11-step playbook below.

## Process tracker

| # | Step | Output | Status |
|---|---|---|---|
| 1 | Freeze the input | `01-frozen-input.md` (pinned sources, stable ids) | **DONE** |
| 2 | Validate the specs | `02-findings.md` (12 findings, each severity + question) | **DONE** |
| 3 | Decide every gap, and gate | `03-decisions.md`; **human approval gate** | **PASSED** (user decisions recorded) |
| 4 | Write the acceptance suite (isolated from code) | `../tests/` — 24 visible + 7 hidden, split per MANIFEST | **DONE** |
| 5 | Write the code, against a finish line | `../lds_bridge.py`, `../lds_broker.py`, fixtures, `../README.md`, `scripts/19-lds-catalogue.sh` | **DONE** (31/31 tests + pilot A–C green) |
| 6 | Independent build gate | `06-build-gate.md` — real SHACL + FC publish on a fresh stack | **PASSED** (3/3 mirrored SDs → 201, class A; totalCount 1→4) |
| 7 | Repair loop | — | **not needed** (gate passed; offline validator agreed with real SHACL) |
| 8 | Judge with the hidden suite | per-story / per-criterion report | hidden suite green (offline doubles); real catalogue-be publish verified at step 6 |
| 9 | Security and robustness | Trivy/Semgrep, SpotBugs, CodeQL, Schemathesis, ZAP | pending |
| 10 | Human review and approval, by risk | approve inputs + evidence; read the risky 5–10% | pending |
| 11 | Deploy and keep it regenerable | `11-deploy-regenerable.md`; `../deploy/regenerate.sh` | **DONE (in-lab)** — deterministic rebuild + idempotent deploy; totalCount stable |

## Layout

```
simpl-open-lab/lds/
├── spec/
│   ├── README.md          # this file — process tracker
│   ├── 01-frozen-input.md # STEP 1 — the pinned, id'd input set (the "what", frozen)
│   ├── 02-findings.md      # STEP 2 — validation findings (to be written)
│   └── 03-decisions.md     # STEP 3 — one decision per gap + the gate (to be written)
└── (code lands here in step 5, mirroring ../destine/)
```

## Id scheme (everything downstream traces back to these)

`US-###` user story · `AC-###` acceptance criterion · `OP-###` interface operation ·
`DC-###` data class · `CW-###` crosswalk rule · `BP-##` business-process step ·
`GL-###` guideline-as-check · `DEC-###` decision (step 3).
