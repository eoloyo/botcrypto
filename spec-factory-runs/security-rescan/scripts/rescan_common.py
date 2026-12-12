"""Shared helpers for the rescan scripts (this machine: builds in /root/scan/builds, results in the repo)."""
import json
from pathlib import Path

BUILDS = Path("/root/scan/builds")
RESULTS = Path(__file__).resolve().parent.parent / "results"
RAW = RESULTS / "raw"
MAX_RAW = 2 * 1024 * 1024


def runs():
    return sorted(p.name.removeprefix("simpl-open-vocabulary-manager-") for p in BUILDS.glob("simpl-open-vocabulary-manager-*"))


def work(run):
    return BUILDS / f"simpl-open-vocabulary-manager-{run}" / "build/work"


def load(run):
    f = RESULTS / f"{run}.json"
    d = json.loads(f.read_text()) if f.exists() else {}
    for k in ("codeql", "schemathesis", "zap_api", "zap_ui"):
        d.setdefault(k, {})
    d.setdefault("errors", [])
    return d


def save(run, d):
    RESULTS.mkdir(exist_ok=True)
    (RESULTS / f"{run}.json").write_text(json.dumps(d, indent=1) + "\n")


def keep_raw(run, src, name):
    """Copy a raw report into results/raw/<run>/ only when it is under 2 MB."""
    src = Path(src)
    if src.exists() and src.stat().st_size < MAX_RAW:
        dst = RAW / run
        dst.mkdir(parents=True, exist_ok=True)
        (dst / name).write_bytes(src.read_bytes())
        return True
    return False
