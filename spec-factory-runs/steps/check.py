#!/usr/bin/env python3
"""Check the process step files and write OVERVIEW.md.

  python3 check.py                      check, and rewrite OVERVIEW.md
  python3 check.py --check              check only; also fails if OVERVIEW.md is out of date
  python3 check.py --refresh DIR        first rebuild official.json from local copies of the official
                                        repositories (DIR holds code/ and foundations/)

Errors (exit 1) are mistakes in the step files. Gaps are things nobody has written down yet;
they are listed in OVERVIEW.md and do not fail the check.
"""
import json
import re
import subprocess
import sys
from pathlib import Path

import yaml

HERE = Path(__file__).resolve().parent
OFFICIAL, OVERVIEW = HERE / "official.json", HERE / "OVERVIEW.md"
INTERFACES = {
    "vocabulary": ("code/vocab-be", "openapi/vocabulary_openapi-tier1.yaml"),
    "schema": ("code/schema-be", "openapi/schema_openapi.yaml"),
}
PROCESSES = {
    "BP02B": ("Manage vocabularies", "bp02b-manage-vocabularies.md"),
    "BP02C": ("Manage resource description schemas", "bp02c-manage-resource-description-schemas.md"),
}
OTHER_SOURCES = {"interface", "login-settings", "process", "own"}
# What starts what: taken from the process flows, used for the diagrams only.
FLOW = {
    "BP02B": [("01", "02", ""), ("04", "02", ""), ("02", "03", "passed"), ("02", "06", "errors or warnings"),
              ("03", "05", "older versions")],
    "BP02C": [("01", "04", ""), ("02", "04", ""), ("04", "05", "passed"), ("04", "07", "errors or warnings"),
              ("05", "06", ""), ("03", "06", "")],
}
METHODS = {"get", "post", "put", "patch", "delete"}


def commit(path):
    return subprocess.run(["git", "-C", str(path), "log", "-1", "--format=%h %cs"],
                          capture_output=True, text=True, check=True).stdout.strip()


def refresh(root):
    found = {"interfaces": {}, "requirements": {}, "steps": {}, "sources": {}}
    for name, (repo, file) in INTERFACES.items():
        spec = yaml.safe_load((root / repo / file).read_text())
        found["sources"][name] = f"{repo.split('/')[-1]} {file} version {spec['info']['version']}, commit {commit(root / repo)}"
        found["interfaces"][name] = {
            f"{method.upper()} {path}": sorted(str(code) for code in body["responses"])
            for path, item in spec["paths"].items() for method, body in item.items() if method in METHODS}
    reqs = root / "foundations/requirements"
    found["sources"]["requirements"] = f"foundations/requirements, commit {commit(reqs)}"
    for process, (_, page) in PROCESSES.items():
        for file in sorted((reqs / "requirements" / process).rglob("*.md")):
            head = file.read_text().split("-->")[0]
            field = lambda key: (re.search(rf"^{key}: *(.*)$", head, re.M) or [None, ""])[1].strip().strip('"')
            if field("key"):
                found["requirements"][field("key")] = {
                    "process": process, "type": field("type"), "status": field("status"), "title": field("summary")}
        pages = root / "foundations/business-processes"
        text = (pages / "bp02-configuration-governance-authority" / page).read_text()
        found["steps"].update(re.findall(rf"^### ({process}\.\d\d)(?: -)? (.+)$", text, re.M))
    found["sources"]["process pages"] = f"foundations/business-processes, commit {commit(pages)}"
    OFFICIAL.write_text(json.dumps(found, indent=1, ensure_ascii=False, sort_keys=True) + "\n")


def check_step(path, step, official):
    errors, gaps = [], []
    err = lambda text: errors.append(f"{path.name}: {text}")
    for key in ("id", "name", "who", "part", "needs", "rules", "proof", "source"):
        if not step.get(key):
            err(f"'{key}' is missing or empty")
    if errors:
        return errors, gaps
    sid = step["id"]
    if not path.name.startswith(sid + "-") or path.parent.name != sid.split(".")[0]:
        err(f"file name or folder does not match id {sid}")
    if step.get("official_step") != (sid in official["steps"]):
        err("official_step does not match the process page")
    if not step["who"].get("roles") and not step["who"].get("note"):
        err("who: give a role, or a note that says why there is none")
    questions = step.get("open_questions")
    if questions is None:
        err("open_questions is missing (use [] for none)")
        questions = []
    for question in questions:
        if not (question.get("id") and question.get("question") and question.get("proposal") and question.get("decision")
                and len(question.get("sides", [])) == 2):
            err(f"open question {question.get('id')}: needs id, question, two sides, a proposal and a decision")
    for part in ("before", "after", "on_error"):
        if not step["rules"].get(part):
            err(f"rules.{part} is empty")
    answers = {str(rule["answer"]) for rule in step["rules"].get("on_error", []) if "answer" in rule}
    if not any("state" in rule for rule in step["rules"].get("on_error", [])) and not sid.endswith(".00"):
        err("rules.on_error does not say what state is left after an error")

    if step.get("calls") is None or (not step["calls"] and not step.get("no_call_reason")):
        err("no call, and no no_call_reason")
    known = set()
    for call in step.get("calls") or []:
        listed = official["interfaces"].get(call["interface"], {})
        if call["call"] in listed:
            known.update(listed[call["call"]])
            if "missing_in_interface" in call:
                err(f"{call['call']} is marked missing but the interface has it")
        elif call.get("missing_in_interface") not in {question["id"] for question in questions}:
            err(f"{call['call']} is not in the {call['interface']} interface")
    if step.get("calls"):
        for code in sorted(answers - known):
            gaps.append(("answer", f"{sid}: our rule uses answer {code}, the interface does not list it"))

    used = step["source"].get("requirements", [])
    if not used and not step["source"].get("note"):
        err("source: no requirement and no note")
    for proof in step["proof"]:
        origin = proof.get("from")
        if not proof.get("test") or not (origin in OTHER_SOURCES or origin in official["requirements"]):
            err(f"proof '{str(proof.get('test'))[:40]}': unknown source {origin}")
        elif origin in official["requirements"] and origin not in used:
            err(f"proof uses {origin}, which is not in source.requirements")
    for number in used:
        if number not in official["requirements"]:
            err(f"requirement {number} does not exist in the official repository")
        elif official["requirements"][number]["process"] != sid.split(".")[0]:
            err(f"requirement {number} belongs to another process")
    return errors, gaps


def load():
    return [(path, yaml.safe_load(path.read_text())) for path in sorted(HERE.glob("BP*/*.yaml"))]


def check_all(steps, official):
    errors, gaps = [], []
    for path, step in steps:
        found, missing = check_step(path, step, official)
        errors += found
        gaps += missing
    if errors:
        return errors, gaps
    ids = [step["id"] for _, step in steps] + [q["id"] for _, step in steps for q in step["open_questions"]]
    errors += [f"id {value} is used twice" for value in sorted({v for v in ids if ids.count(v) > 1})]
    errors += [f"no file for official step {sid}" for sid in sorted(set(official["steps"]) - set(ids))]
    # Several steps share one call, so an answer counts as explained when any of them explains it.
    called = {}
    for _, step in steps:
        answers = {str(rule["answer"]) for rule in step["rules"]["on_error"] if "answer" in rule}
        for call in step["calls"]:
            called.setdefault((call["interface"], call["call"]), set()).update(answers)
    for (interface, call), answers in sorted(called.items()):
        gaps += [("rule", f"{interface}: {call} can answer {code}, no step explains when")
                 for code in official["interfaces"][interface].get(call, []) if code >= "400" and code not in answers]
    for interface, calls in official["interfaces"].items():
        gaps += [("call", f"{interface}: {call} is in the interface, but in no step")
                 for call in sorted(calls) if (interface, call) not in called and not call.endswith("/health")]
    used = {number for _, step in steps for number in step["source"]["requirements"]}
    gaps += [("requirement", f"{number} ({item['status']}): {item['title']}")
             for number, item in sorted(official["requirements"].items(), key=lambda pair: int(pair[0][6:]))
             if item["type"] in ("Story", "L1 Requirement") and number not in used]
    return errors, gaps


GAP_TITLES = {
    "answer": "Answers we need that the interface does not list",
    "rule": "Answers in the interface that no rule explains",
    "call": "Calls in the interface that belong to no step",
    "requirement": "Requirements that no step file uses",
}


def overview(steps, official, gaps):
    out = ["# Overview of the steps", "",
           "This page is made by `check.py` from the step files. Do not edit it by hand.", "",
           "Compared with:", ""]
    out += [f"- {name}: {text}" for name, text in sorted(official["sources"].items())]
    for process, (title, _) in PROCESSES.items():
        mine = [step for _, step in steps if step["id"].startswith(process)]
        out += ["", f"## {process} {title}", "", "```mermaid", "flowchart LR"]
        for step in mine:
            sid, short = step["id"], step["id"].split(".")[1]
            lines = f'{sid}<br/>{step["name"]}'
            out.append(f'  s{short}["{lines}"]' if step["official_step"] else f'  s{short}("{lines}")')
        out += [f"  s{a} -->{f'|{label}|' if label else ''} s{b}" for a, b, label in FLOW[process]]
        out += ["```", "", "Rounded boxes are not steps on the official process page.", "",
                "| Step | Who | Calls | Tests | Open questions |", "|---|---|---|---|---|"]
        for step in mine:
            path = next(path for path, item in steps if item is step)
            calls = "<br>".join(f"`{call['call']}`" for call in step["calls"]) or "none"
            out.append(f"| [{step['id']}]({path.relative_to(HERE)}) {step['name']} | "
                       f"{'<br>'.join(step['who'].get('roles') or ['automatic'])} | {calls} | {len(step['proof'])} | "
                       f"{', '.join(q['id'] for q in step['open_questions']) or 'none'} |")
    out += ["", "## Open questions and decisions", "",
            "Each choice is ours, made for this project. None of them is an official Simpl-Open decision."]
    for _, step in steps:
        for item in step["open_questions"]:
            out += ["", f"**{item['id']} ({step['id']}). {item['question']}**", ""]
            out += [f"- {side}" for side in item["sides"]] + [f"- Choice ({item['decision']}): {item['proposal']}"]
    out += ["", "## Gaps found by the script"]
    for kind, title in GAP_TITLES.items():
        found = [text for group, text in gaps if group == kind]
        out += ["", f"### {title} ({len(found)})", ""] + ([f"- {text}" for text in found] or ["None."])
    return "\n".join(out) + "\n"


def main(argv):
    if argv[:1] == ["--refresh"] and len(argv) == 2:
        refresh(Path(argv[1]))
    elif argv not in ([], ["--check"]):
        sys.exit(__doc__)
    official, steps = json.loads(OFFICIAL.read_text()), load()
    errors, gaps = check_all(steps, official)
    if errors:
        sys.exit("\n".join(["ERRORS:"] + errors))
    text = overview(steps, official, gaps)
    if argv == ["--check"]:
        if not OVERVIEW.exists() or OVERVIEW.read_text() != text:
            sys.exit("OVERVIEW.md is out of date: run python3 check.py")
    else:
        OVERVIEW.write_text(text)
    counts = ", ".join(f"{sum(group == kind for group, _ in gaps)} {kind}" for kind in GAP_TITLES)
    print(f"{len(steps)} step files, {sum(len(s['proof']) for _, s in steps)} tests, "
          f"{sum(len(s['open_questions']) for _, s in steps)} open questions, 0 errors; gaps: {counts}")


if __name__ == "__main__":
    main(sys.argv[1:])
