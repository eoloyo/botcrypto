#!/usr/bin/env python3
"""Start a light staged run from an earlier run's finished build: only what still fails gets model work.

  staged-from.py <from-run> <new-run>      then: STAGED_PLAN=0 staged-run.py <new-run> <model> <effort>

Copies the earlier run's specification inputs and its build (work/) into a new run folder and marks every stage as
built, so the runner starts each stage with its gate: a stage that passes costs no model time; one that fails gets
the repairs (with the run's features: API slices, full failure lists, short fresh repair sessions). The acceptance
suite is set up fresh by the runner. The new run is judged like any other at the end."""
import json, shutil, sys
from pathlib import Path
RUNS = Path("/root/src/spec-factory-runs")
src, new = sys.argv[1], sys.argv[2]
S, D = RUNS / f"simpl-open-vocabulary-manager-{src}", RUNS / f"simpl-open-vocabulary-manager-{new}"
if D.exists(): sys.exit(f"{D} exists")
(D / "build").mkdir(parents=True); (D / "logs").mkdir()
meta = json.loads((S / "RUN.json").read_text()); meta["run"] = new; meta["built_from"] = src
(D / "RUN.json").write_text(json.dumps(meta, indent=1))
shutil.copytree(S / "build/input", D / "build/input")
shutil.copytree(S / "build/work", D / "build/work", symlinks=True)
if (S / "tests/input").exists(): shutil.copytree(S / "tests/input", D / "tests/input")
stages = ["backend-core", "backend-create", "backend-list", "backend-versions", "backend-external", "backend-store-down",
          "backend", "ui-list", "ui-create", "ui-details", "ui-status", "ui-external", "ui-a11y", "final"]
(D / "staged-state.json").write_text(json.dumps({"built_from": src, "stages": {
    s: {"started": True, "agent_done": True, "rounds": 0, "gate_first": True} for s in stages}}, indent=1))
print(f"{D}: build of {src} copied; {len(stages)} stages start with their gate")
