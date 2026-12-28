#!/usr/bin/env python3
"""Sort the input of a factory run per step: writes INPUT/steps/.

  python3 make-input.py INPUT --as book|today

INPUT is the input folder that the factory prepared for a writer (decisions/, specs/). Each file in INPUT/steps/ holds
one step sheet with the full text of the decisions and stories that belong to it. Nothing is left out: the script
stops when a decision or story is in no sheet. The original files stay in place, for looking things up.
"""
import json
import sys
from pathlib import Path

import yaml

HERE = Path(__file__).resolve().parent


def swap(node, ours, book):
    """Replace one exact text anywhere in a sheet; return how often it was found."""
    found = 0
    for key, value in list(node.items() if isinstance(node, dict) else enumerate(node)):
        if value == ours:
            node[key] = book
            found += 1
        elif isinstance(value, (dict, list)):
            found += swap(value, ours, book)
    return found


def bullets(title, lines):
    return [f"## {title}", ""] + [f"- {line}" for line in lines] + [""] if lines else []


def sheet_text(step):
    who = ", ".join(step["who"].get("roles") or []) or "automatic"
    note = step["who"].get("note")
    errors = [f"Answer {rule['answer']}: {rule['when']}" if "answer" in rule else rule["state"]
              for rule in step["rules"]["on_error"]]
    return [f"Who: {who}.{' ' + note if note else ''}", "",
            f"Part: {step['part']}. Needs: {', '.join(step['needs'])}.", "",
            *bullets("Calls", [f"`{call['call']}`" for call in step["calls"]]),
            *bullets("True before", step["rules"]["before"]), *bullets("True after", step["rules"]["after"]),
            *bullets("On an error", errors), *bullets("How it is proved", [proof["test"] for proof in step["proof"]])]


def decision_text(item):
    lines = [f"**{item['id']} {item['topic']}.** {item['decision']}"]
    if item.get("later_change"):
        lines.append(f"Later change, read together: {item['later_change']}")
    return "\n".join(lines) + "\n"


def main(argv):
    if len(argv) != 3 or argv[1] != "--as" or argv[2] not in ("book", "today"):
        sys.exit(__doc__)
    source, choice = Path(argv[0]), argv[2]
    plan = yaml.safe_load((HERE / "map.yaml").read_text())
    book = {item["id"]: item for item in json.loads((source / "decisions/decisions.json").read_text())}
    stories = {path.stem: path.read_text() for path in (source / "specs/stories").glob("*.md")}
    for kind, known in (("decisions", book), ("stories", stories)):
        used = {name for sheet in plan["sheets"].values() for name in sheet[kind]}
        if used != set(known):
            sys.exit(f"{kind}: in no sheet {sorted(set(known) - used)}, unknown {sorted(used - set(known))}")

    steps = {path.name.split("-")[0]: yaml.safe_load(path.read_text())
             for path in (HERE.parent / "BP02B").glob("*.yaml")}
    missing = set(steps) - set(plan["sheets"]) - set(plan["leave_out"])
    if missing:
        sys.exit(f"step files without a sheet: {sorted(missing)}")
    if choice == "book":
        for number, changes in plan["against_the_book"].items():
            for change in changes:
                if swap(steps[change["file"]], change["ours"], change["book"]) != 1:
                    sys.exit(f"{number}: text not found exactly once in {change['file']}: {change['ours']}")
    for step in steps.values():   # the book is more exact than the interface here (D44)
        for rule in step["rules"]["on_error"]:
            if rule.get("answer") == 500 and rule["when"].startswith(("The store cannot", "The store fails")):
                rule["answer"] = 503

    out = source / "steps"
    out.mkdir()
    index = ["# Read this first", "",
             "All input for this component, sorted per step. Build one sheet at a time, in the order below.",
             "Every decision and story of `../decisions/` and `../specs/stories/` is in at least one sheet, in full, so there",
             "is no need to read those folders. The exact fields are in `../specs/api/`.", "",
             "When texts in one sheet differ, a decision (D, E, Q) wins over the summary at the top and over the stories.", ""]
    if choice == "today":
        index += ["Exception: these newer choices win over the decisions they name:", ""]
        for number, changes in plan["against_the_book"].items():
            index += [f"- {number}: {change['ours']} This replaces: {change['book']}" for change in changes]
        index.append("")
    for number, (name, sheet) in enumerate(plan["sheets"].items(), 1):
        step = steps.get(name)
        title = f"{name} {step['name']}" if step else name
        file = f"{number:02d}-{title.lower().replace(':', '').replace(',', '').replace(' ', '-')}.md"
        text = [f"# {title}", ""] + (sheet_text(step) if step else [])
        text += ["## Decisions", ""] + [decision_text(book[i]) for i in sheet["decisions"] if book[i]["status"] != "withdrawn"]
        if sheet["stories"]:
            text += ["## Stories", ""] + [stories[i].replace("\n## ", "\n#### ").replace("# SIMPL", "### SIMPL", 1)
                                          for i in sheet["stories"]]
        (out / file).write_text("\n".join(text) + "\n")
        index.append(f"{number}. [{title}]({file})")
    (out / "README.md").write_text("\n".join(index) + "\n")
    sizes = [path.stat().st_size for path in out.glob("*.md")]
    print(f"{len(sizes)} files, {sum(sizes) // 1000} kB, largest {max(sizes) // 1000} kB, choices as {choice}")


if __name__ == "__main__":
    main(sys.argv[1:])
