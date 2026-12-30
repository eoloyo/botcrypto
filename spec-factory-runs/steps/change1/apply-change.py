#!/usr/bin/env python3
"""Put change 1 into a copy of a finished run: the decisions into its input, the scenarios into its suite.

  python3 apply-change.py input DIR     DIR is build/input or tests/input of the new run
  python3 apply-change.py tests DIR     DIR is tests/work of the new run

Every text that is replaced must be there exactly as often as expected, otherwise the script stops and writes nothing.
"""
import hashlib
import json
import shutil
import sys
from pathlib import Path

import yaml

HERE = Path(__file__).resolve().parent
NEW = yaml.safe_load((HERE / "decisions.yaml").read_text())
SKIP = {".venv", "node_modules", "reports", "__pycache__"}

DEPRECATED_V1 = ("""    Then the response status is 201
    And the response JSON field "validationWarnings" has 1 entries
    And the warning with code "deprecatedVocabularyReference" has description "Referenced internal vocabulary 'Target{run}' version 1 is deprecated. Use version 2, the latest ACTIVE version."
    And the warning with code "deprecatedVocabularyReference" has location "prefix 'target' -> '{contentBase}/content/Target{run}/versions/1#'"
""", """    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has 1 issues
    And the issue named "vocabularyFile" has type "urn:problem-type:belgif:input-validation:invalidInput" and is in "body"
    And the issue named "vocabularyFile" has detail "Referenced internal vocabulary 'Target{run}' version 1 is deprecated. Use version 2, the latest ACTIVE version."
    And the issue named "vocabularyFile" has location "prefix 'target' -> '{contentBase}/content/Target{run}/versions/1#'"
    And no vocabulary named Consumer{run} is listed
""")

# file, old text, new text: the scenarios of the locked suite that describe the old behaviour
EDITS = [
    ("vocabulary_creation.feature", """@D3 @D24
  Scenario: A created vocabulary can be deprecated and reactivated without changing version status""",
     """@D214 @D24
  Scenario: A created vocabulary and its only version are deprecated and reactivated together"""),
    ("vocabulary_creation.feature", """    And the response JSON field "status" is "DEPRECATED"
    And version 1 of "Vocab{run}" has version status "ACTIVE"
""", """    And the response JSON field "status" is "DEPRECATED"
    And version 1 of "Vocab{run}" has version status "DEPRECATED"
"""),
    ("vocabulary_versions.feature", """@D4 @D25
  Scenario: A vocabulary status PATCH updates only the vocabulary date""",
     """@D214 @D25
  Scenario: A vocabulary status PATCH updates the vocabulary and only the versions that change"""),
    ("vocabulary_versions.feature", "    And the vocabulary PATCH changed only the vocabulary date\n",
     "    And the vocabulary PATCH changed the vocabulary date and only the status and date of version 2\n"),
    ("vocabulary_versions.feature", """@D3 @D208
  Scenario: A new version of a DEPRECATED vocabulary leaves the vocabulary status unchanged""",
     """@D213
  Scenario: A new version of a DEPRECATED vocabulary makes the vocabulary ACTIVE again"""),
    ("vocabulary_versions.feature", """    And vocabulary "Vocab{run}" has vocabulary status "DEPRECATED"
    And version 2 of "Vocab{run}" has version status "ACTIVE"
""", """    And vocabulary "Vocab{run}" has vocabulary status "ACTIVE"
    And version 1 of "Vocab{run}" has version status "DEPRECATED"
    And version 2 of "Vocab{run}" has version status "ACTIVE"
"""),
    ("validation.feature", """@D11 @D47 @D65
  Scenario: A deprecated internal reference warns and recommends the latest ACTIVE version""",
     """@D212 @D47 @D65 @negative
  Scenario: A deprecated internal reference is refused and recommends the latest ACTIVE version"""),
    ("validation.feature", *DEPRECATED_V1),
    ("validation.feature", """@D3 @D11 @D47 @D208
  Scenario: A reference to a DEPRECATED vocabulary warns without recommending a version""",
     """@D3 @D212 @D47 @negative
  Scenario: A reference to a DEPRECATED vocabulary is refused without recommending a version"""),
    ("validation.feature", """    Then the response status is 201
    And the warning with code "deprecatedVocabularyReference" has description "Referenced internal vocabulary 'Target{run}' version 1 is deprecated. The vocabulary 'Target{run}' is deprecated."
""", """    Then the response status is 400
    And the response has 1 issues
    And the issue named "vocabularyFile" has detail "Referenced internal vocabulary 'Target{run}' version 1 is deprecated. The vocabulary 'Target{run}' is deprecated."
    And no vocabulary named Consumer{run} is listed
"""),
    ("validation.feature", """@D10 @D11 @D12 @D47 @D65
  Scenario: Deprecated reference warnings apply to a new version""",
     """@AC_SIMPL-18184_AC2 @D8 @D10 @D212 @D12 @D47 @D65 @negative
  Scenario: A new version with a deprecated reference is refused and changes nothing"""),
    ("validation.feature", """    And a vocabulary "Consumer{run}" exists
    And the request file content is:
      \"\"\"
      @prefix ex: <http://example.org/{run}/> .
      @prefix target: <{contentBase}/content/Target{run}/versions/1#> .
""", """    And a vocabulary "Consumer{run}" exists
    And the current history of "Consumer{run}" is recorded
    And the request file content is:
      \"\"\"
      @prefix ex: <http://example.org/{run}/> .
      @prefix target: <{contentBase}/content/Target{run}/versions/1#> .
"""),
    ("validation.feature", """    Then the response status is 201
    And the response JSON field "version" is 2
    And the response JSON field "validationWarnings" has 1 entries
    And the response has validation warning with code "deprecatedVocabularyReference"
    And the warning with code "deprecatedVocabularyReference" has description "Referenced internal vocabulary 'Target{run}' version 1 is deprecated. Use version 2, the latest ACTIVE version."
    And the warning with code "deprecatedVocabularyReference" has location "prefix 'target' -> '{contentBase}/content/Target{run}/versions/1#'"
""", """    Then the response status is 400
    And the response has 1 issues
    And the issue named "vocabularyFile" has detail "Referenced internal vocabulary 'Target{run}' version 1 is deprecated. Use version 2, the latest ACTIVE version."
    And the issue named "vocabularyFile" has location "prefix 'target' -> '{contentBase}/content/Target{run}/versions/1#'"
    And the history of "Consumer{run}" matches the recorded history
"""),
    ("vocabulary_forms_ui.feature", """@D11 @D14 @D47 @D90 @D109
  Scenario: A deprecated reference warns and recommends the latest ACTIVE version""",
     """@D212 @D14 @D47 @D90 @negative
  Scenario: A deprecated reference blocks the creation and recommends the latest ACTIVE version"""),
    ("vocabulary_forms_ui.feature", """    Then the UI path is "/vocabularies/LegacyReference{run}"
    And the UI status contains "Version 1 of LegacyReference{run} was created."
    And the UI region "Validation warnings" is visible
    And the UI status contains "1 warning found"
    And the UI region "Validation warnings" contains "Referenced internal vocabulary 'Legacy{run}' version 1 is deprecated. Use version 2, the latest ACTIVE version."
    And the UI region "Validation warnings" contains "prefix 'legacy' -> '{contentBase}/content/Legacy{run}/versions/1'"
    And the UI vocabulary "LegacyReference{run}" still has 1 version
""", """    Then the UI region "Validation report" is visible
    And the UI alert contains "1 error found"
    And the UI region "Validation report" contains "Referenced internal vocabulary 'Legacy{run}' version 1 is deprecated. Use version 2, the latest ACTIVE version."
    And the UI region "Validation report" contains "prefix 'legacy' -> '{contentBase}/content/Legacy{run}/versions/1'"
    And the UI path is "/vocabularies/new"
    And no UI vocabulary "LegacyReference{run}" exists
"""),
    ("vocabulary_forms_ui.feature", """@D11 @D47
  Scenario: A reference to a deprecated vocabulary warns without a version recommendation""",
     """@D212 @D47 @negative
  Scenario: A reference to a deprecated vocabulary is refused without a version recommendation"""),
    ("vocabulary_forms_ui.feature", """    Then the UI path is "/vocabularies/OldReference{run}"
    And the UI region "Validation warnings" contains "Referenced internal vocabulary 'OldVocab{run}' version 1 is deprecated. The vocabulary 'OldVocab{run}' is deprecated."
    And the UI region "Validation warnings" does not contain "Use version"
""", """    Then the UI region "Validation report" contains "Referenced internal vocabulary 'OldVocab{run}' version 1 is deprecated. The vocabulary 'OldVocab{run}' is deprecated."
    And the UI region "Validation report" does not contain "Use version"
    And no UI vocabulary "OldReference{run}" exists
"""),
    ("vocabulary_queries.feature", """    And the response JSON field "items.2.latest" is false
    And the response JSON field "items.2.status" is "ACTIVE"
""", """    And the response JSON field "items.2.latest" is false
    And the response JSON field "items.2.status" is "DEPRECATED"
"""),
]


def replace_once(text, old, new, where):
    if text.count(old) != 1:
        sys.exit(f"{where}: found {text.count(old)} times instead of once: {old[:90]!r}")
    return text.replace(old, new)


def change_input(folder):
    path = folder / "decisions/decisions.json"
    book = json.loads(path.read_text())
    by_id = {item["id"]: item for item in book}
    if by_id.keys() & {item["id"] for item in NEW}:
        sys.exit("the change is already in this input")
    out = {}
    for item in NEW:
        book.append({"id": item["id"], "topic": item["topic"], "closes": [], "decision": item["decision"],
                     "changes": item["changes"], "status": "accepted", "basis": f"Choice {item['choice']} of the step files, accepted 2026-12-28.",
                     "affects": ["code", "ui", "tests"]})
        for old in item["changes"]:
            note = f"changed by {item['id']}, which wins: {item['topic'][0].lower() + item['topic'][1:]}"
            by_id[old]["later_change"] = "; ".join(filter(None, [by_id[old].get("later_change"), note]))
    out[path] = json.dumps(book, indent=1, ensure_ascii=False) + "\n"
    changed = "".join(f"\n**{item['id']} {item['topic']}.** Changes {', '.join(item['changes'])}. {item['decision']}\n" for item in NEW)
    text = ("\n## Change 1: these four decisions are the newest and win over every other text\n" + changed)
    listing = folder / "decisions/decisions.md"
    out[listing] = listing.read_text().rstrip("\n") + "\n" + text
    if (folder / "steps").is_dir():
        out[folder / "steps/00-change-1.md"] = text.lstrip("\n")
        readme = folder / "steps/README.md"
        out[readme] = replace_once(readme.read_text(), "# Read this first\n", "# Read this first\n\n**The newest change comes first: [change 1](00-change-1.md). "
                                   "Its four decisions win over every sheet below.**\n", "steps/README.md")
        plan = yaml.safe_load((HERE.parent / "trial/map.yaml").read_text())["against_the_book"]
        for name in ("V2", "V3", "V7", "V8"):       # the summaries at the top of the sheets
            for change in plan[name]:
                sheet, = (folder / "steps").glob(f"*-{change['file'].lower()}-*.md")
                out[sheet] = replace_once(out.get(sheet) or sheet.read_text(), f"- {change['book']}\n", f"- {change['ours']}\n", sheet.name)
        for sheet in sorted((folder / "steps").glob("[01]*.md")):
            text = out.get(sheet) or sheet.read_text()
            for item in NEW:
                for old in item["changes"]:
                    head = f"**{old} {by_id[old]['topic']}.** "
                    text = text.replace(head, f"{head}(Changed by {item['id']}, see change 1.) ")
            out[sheet] = text
    for file, text in out.items():
        file.write_text(text)
    print(f"{len(NEW)} decisions added to {folder}; {len(out)} files written")


def change_tests(folder):
    features = folder / "features"
    texts = {}
    for name, old, new in EDITS:
        texts[name] = replace_once(texts.get(name) or (features / name).read_text(), old, new, name)
    for name, text in texts.items():
        (features / name).write_text(text)
    for name in ("change1.feature", "change1_ui.feature"):
        shutil.copy(HERE / name, features / name)
    shutil.copy(HERE / "change1_steps.py", features / "steps/change1_steps.py")
    coverage = folder / "COVERAGE.md"
    text = coverage.read_text()
    coverage.write_text(text.replace("D11 and D47 require a non-blocking warning; the UI scenarios follow the later decisions and show the warning.",
                                     "D212 follows it: change 1 made it a blocking error, and the scenarios test that."))
    lock = hashlib.sha256()
    for path in sorted(p for p in folder.rglob("*") if p.is_file() and not SKIP & set(p.relative_to(folder).parts)):
        lock.update(f"{path.relative_to(folder)} {hashlib.sha256(path.read_bytes()).hexdigest()}\n".encode())
    print(f"{len(EDITS)} texts changed in {len(texts)} files, 2 feature files added; lock {lock.hexdigest()}")


if __name__ == "__main__":
    if len(sys.argv) != 3 or sys.argv[1] not in ("input", "tests"):
        sys.exit(__doc__)
    {"input": change_input, "tests": change_tests}[sys.argv[1]](Path(sys.argv[2]))
