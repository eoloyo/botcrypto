#!/usr/bin/env python3
"""Put change 2 into a copy of a run that already has change 1.   apply-change.py input DIR | tests DIR   (as in ../change1)"""
import hashlib
import json
import shutil
import sys
from pathlib import Path

import yaml

HERE = Path(__file__).resolve().parent
NEW = yaml.safe_load((HERE / "decisions.yaml").read_text())
SKIP = {".venv", "node_modules", "reports", "__pycache__"}
PATCHED = '    And version 1 of vocabulary "Vocab{run}" has version status "ACTIVE"\n'
# scenarios of change 1 that made a version ACTIVE in a deprecated vocabulary; that can no longer happen
EDITS = [
    ("""  @D212 @D3 @D47 @negative
  Scenario: A version set back to ACTIVE in a deprecated vocabulary is still refused as a reference
    Given I am authenticated as "ga-admin"
    And a deprecated vocabulary "Target{run}" exists
    And version 1 of vocabulary "Target{run}" has version status "ACTIVE"
    And vocabulary "Target{run}" has vocabulary status "DEPRECATED"
""", """  @D212 @D3 @D47 @negative
  Scenario: A version that was ACTIVE by hand before its vocabulary was deprecated is refused as a reference
    Given I am authenticated as "ga-admin"
    And a vocabulary "Target{run}" has 2 versions
    And version 1 of vocabulary "Target{run}" has version status "ACTIVE"
    And vocabulary "Target{run}" is changed to vocabulary status "DEPRECATED"
"""),
    ("""  Scenario: Activating a vocabulary deprecates an older version that was set back by hand
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" has 2 versions
    And vocabulary "Vocab{run}" is changed to vocabulary status "DEPRECATED"
""" + PATCHED, """  Scenario: Activating a vocabulary does not bring back an older version that was ACTIVE by hand
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" has 2 versions
""" + PATCHED + """    And vocabulary "Vocab{run}" is changed to vocabulary status "DEPRECATED"
"""),
    ("""    And vocabulary "Vocab{run}" is changed to vocabulary status "DEPRECATED"
""" + PATCHED + """    And the current history of "Vocab{run}" is recorded
""", """    And vocabulary "Vocab{run}" is changed to vocabulary status "DEPRECATED"
    And the current history of "Vocab{run}" is recorded
"""),
]

# found after the first run: this older scenario also made a version ACTIVE in a deprecated vocabulary; the two steps change places
DEPRECATE = '''    When I send "PATCH" to "/vocabularies/Vocab{run}" with JSON:
      """
      {"status": "DEPRECATED"}
      """
    Then the response status is 200
'''
ACTIVATE = '''    When I send "PATCH" to "/vocabularies/Vocab{run}/versions/1" with JSON:
      """
      {"status": "ACTIVE"}
      """
    Then the response status is 200
'''
OUTDATED = (DEPRECATE + ACTIVATE, ACTIVATE + DEPRECATE)


def once(text, old, new, where):
    if text.count(old) != 1:
        sys.exit(f"{where}: found {text.count(old)} times instead of once: {old[:90]!r}")
    return text.replace(old, new)


def change_input(folder):
    path = folder / "decisions/decisions.json"
    book = json.loads(path.read_text())
    by_id = {item["id"]: item for item in book}
    if "D214" not in by_id or "D215" in by_id:
        sys.exit("this input must have change 1 and not yet change 2")
    out = {}
    for item in NEW:
        book.append({"id": item["id"], "topic": item["topic"], "closes": [], "decision": item["decision"], "changes": item["changes"],
                     "status": "accepted", "basis": "Accepted by the owner on 2026-12-30.", "affects": ["code", "tests"]})
        for old in item["changes"]:
            note = f"changed by {item['id']}, which wins: {item['topic'][0].lower() + item['topic'][1:]}"
            by_id[old]["later_change"] = "; ".join(filter(None, [by_id[old].get("later_change"), note]))
    out[path] = json.dumps(book, indent=1, ensure_ascii=False) + "\n"
    text = "\n## Change 2: these two decisions are the newest and win over every other text, change 1 included\n" + "".join(
        f"\n**{item['id']} {item['topic']}.** Changes {', '.join(item['changes'])}. {item['decision']}\n" for item in NEW)
    listing = folder / "decisions/decisions.md"
    out[listing] = listing.read_text().rstrip("\n") + "\n" + text
    if (folder / "steps").is_dir():
        for sheet in sorted((folder / "steps").glob("[01]*.md")):
            body = sheet.read_text()
            for item in NEW:
                for old in item["changes"]:
                    head = f"**{old} {by_id[old]['topic']}.** "
                    body = body.replace(head, f"{head}(Changed by {item['id']}, see change 2.) ")
            out[sheet] = body
        out[folder / "steps/00-change-2.md"] = text.lstrip("\n")
        readme = folder / "steps/README.md"
        out[readme] = once(readme.read_text(), "# Read this first\n", "# Read this first\n\n**The newest change comes first: [change 2](00-change-2.md). "
                           "Its two decisions win over change 1 and every sheet below.**\n", "steps/README.md")
    for file, body in out.items():
        file.write_text(body)
    print(f"{len(NEW)} decisions added to {folder}; {len(out)} files written")


def change_tests(folder):
    features = folder / "features"
    text = (features / "change1.feature").read_text()
    for old, new in EDITS:
        text = once(text, old, new, "change1.feature")
    (features / "change1.feature").write_text(text)
    routing = features / "security_health_routing.feature"
    routing.write_text(once(routing.read_text(), *OUTDATED, routing.name))
    shutil.copy(HERE / "change2.feature", features / "change2.feature")
    shutil.copy(HERE / "change2_steps.py", features / "steps/change2_steps.py")
    lock = hashlib.sha256()
    for path in sorted(p for p in folder.rglob("*") if p.is_file() and not SKIP & set(p.relative_to(folder).parts)):
        lock.update(f"{path.relative_to(folder)} {hashlib.sha256(path.read_bytes()).hexdigest()}\n".encode())
    print(f"{len(EDITS)} texts changed in change1.feature, 1 in security_health_routing.feature, 1 feature file added; lock {lock.hexdigest()}")


if __name__ == "__main__":
    if len(sys.argv) != 3 or sys.argv[1] not in ("input", "tests"):
        sys.exit(__doc__)
    {"input": change_input, "tests": change_tests}[sys.argv[1]](Path(sys.argv[2]))
