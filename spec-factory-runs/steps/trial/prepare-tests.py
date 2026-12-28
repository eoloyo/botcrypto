#!/usr/bin/env python3
"""Make the locked test suite of the trial: a copy of an accepted suite plus extra.feature.

  python3 prepare-tests.py SUITE NEW

SUITE is the tests/work folder of an accepted run. NEW must not exist yet. No scenario of SUITE is changed. The script
stops when a test of the step files has no scenario, and prints a fingerprint of the result (the lock).
"""
import hashlib
import re
import shutil
import sys
from importlib.machinery import SourceFileLoader
from pathlib import Path

import yaml

HERE = Path(__file__).resolve().parent
swap = SourceFileLoader("make_input", str(HERE / "make-input.py")).load_module().swap


def main(argv):
    if len(argv) != 2:
        sys.exit(__doc__)
    suite, new = map(Path, argv)
    shutil.copytree(suite, new, ignore=shutil.ignore_patterns(".venv", "node_modules", "reports", "__pycache__"))
    shutil.copy(HERE / "extra.feature", new / "features/bp02b_extra.feature")
    names = re.findall(r"^\s*Scenario(?: Outline)?: (.+?)\s*$",
                       "\n".join(path.read_text() for path in (new / "features").glob("*.feature")), re.M)
    plan, links = (yaml.safe_load((HERE / name).read_text()) for name in ("map.yaml", "tests-map.yaml"))
    steps = {step["id"]: step for step in map(yaml.safe_load, (p.read_text() for p in (HERE.parent / "BP02B").glob("*.yaml")))
             if step["id"] not in plan["leave_out"]}
    for changes in plan["against_the_book"].values():
        for change in changes:
            swap(steps[change["file"]], change["ours"], change["book"])
    wrong = [f"{sid}: no scenario for '{proof['test']}'" for sid, step in sorted(steps.items())
             for proof in step["proof"] if links.get(sid, {}).get(proof["test"]) not in names]
    if wrong or len(names) != len(set(names)):
        shutil.rmtree(new)
        sys.exit("\n".join(wrong) or "two scenarios have the same name")
    lock = hashlib.sha256()
    for path in sorted(path for path in new.rglob("*") if path.is_file()):
        lock.update(f"{path.relative_to(new)} {hashlib.sha256(path.read_bytes()).hexdigest()}\n".encode())
    print(f"{sum(len(step['proof']) for step in steps.values())} tests of the step files have a scenario; "
          f"{len(names)} scenarios in the suite; lock {lock.hexdigest()}")


if __name__ == "__main__":
    main(sys.argv[1:])
