#!/usr/bin/env python3
"""Staged build: the code writer works in small stages with a machine check after each, instead of one huge step 50.

Stages (each a fresh Vibe session; a failing gate resumes that stage's session with the failures, or with
fresh_repairs starts a new session from work/NOTES.md):
  backend-core, backend-create, backend-list, backend-versions, backend-external, backend-store-down (backend_slices)
               the API one group of operations at a time, each against its own feature files, with an API regression check
  backend      the whole stack and API (UI only a placeholder), against the given acceptance suite (api, store-down);
               with backend_slices only the check of the whole API and its repairs
  ui-list, ui-create, ui-details, ui-status, ui-external, ui-a11y
               one UI screen at a time: a checklist from the spec's UI decisions and that screen's acceptance feature
  final        the whole acceptance suite, the full decision checklist, the deliverables of the brief
Every gate also checks:
  - start-up: the stack starts twice from scratch (volumes removed, generated .env removed), health, token, UI;
  - decision checklist: work/DECISION-TESTS.json maps every testable decision of the stage to own tests (files in work/
    that name the decision id) and a result;
  - backend and final also: server-edge checks (STAGED_EDGE_PROBES=0 turns them off): six raw requests that the HTTP
    server or proxy answers before the application runs (bad encoding, encoded slash, unknown method, TRACE, URL and
    header too large), each with the status and problem+json body the decisions ask for. They turn the scenarios most
    earlier builds failed into a factory check. A few run-14 scenarios test the same answers, so builds run with these
    checks are not strictly comparable with earlier builds on those scenarios.
  - lint (every stage; STAGED_LINT=0 turns it off): staged-lint.py, Semgrep rules from defects seen before (D92, D158),
    hadolint, the compose file (D152), and no silenced checks or skipped tests unless DEVIATIONS.md justifies them;
  - plan (STAGED_PLAN=0 turns it off): stage 0 writes work/PLAN.md (files, order, risks, and a Proof line per stage-1
    decision that needs tests) before any code; backend and final check it is still complete;
  - diagnostics (STAGED_DIAGNOSTICS=0): a failed start adds the failing containers' last log lines and health output.
  - count_ran: scenarios excluded by tag are not counted (the API run counted 55 UI and store-down scenarios as failing);
  - full_failures: every failing scenario with its request steps, the failing check and the whole error;
  - short_repairs: more repairs of 30 minutes (3 per backend slice, 4 for the whole API, 2 for final);
  - fresh_repairs: each repair is a new session with the stage's task, the failures and work/NOTES.md as handover.
Features are decided at a run's first launch and kept in staged-state.json; a run set up before them has none.
The agent sees acceptance/ read-only (vibe-ollama mounts it so; only acceptance/reports is writable).
The acceptance suite is DeepSeek's dssuite1 (given to the model in build/acceptance/, fingerprinted, token cache fixed);
Barry's run-14 suite stays held out and judges at the end.
Restart-safe (staged-state.json). Usage: staged-run.py <run> [model] [effort]"""
import json, os, re, shutil, subprocess, sys, time, importlib.util, hashlib
from pathlib import Path
RUN = sys.argv[1]; MODEL = sys.argv[2] if len(sys.argv) > 2 else "mistral-large-4"; EFFORT = sys.argv[3] if len(sys.argv) > 3 else "medium"
os.environ["GATE_HARNESS"] = "vibe"
spec = importlib.util.spec_from_file_location("g", "/root/bin/gate-run.py"); G = importlib.util.module_from_spec(spec)
_argv = sys.argv; sys.argv = ["g", RUN, MODEL, EFFORT]; spec.loader.exec_module(G); sys.argv = _argv
R, Q, RUNS = G.R, G.Q, G.RUNS; B = R / "build"; W = B / "work"; A = B / "acceptance"
H = RUNS / "_held" / RUN; STATE = R / "staged-state.json"; G.LOG = RUNS / f"staged-{RUN}.log"; log = G.log
SUITE = RUNS / "simpl-open-vocabulary-manager-dssuite1/tests/work"
DEC = {d["id"]: d for d in json.loads((B / "input/decisions/decisions.json").read_text())}
def st(): return json.loads(STATE.read_text()) if STATE.exists() else {}
def save(s): STATE.write_text(json.dumps(s, indent=1))
def _features():
    """Which checks this run uses, decided at its first launch and kept in its state, so a restart keeps its rules.
    A run set up before features existed (mistralstaged1) has none of them."""
    s = st()
    if "features" not in s:
        on = lambda k: os.environ.get(k, "1") != "0"
        s["features"] = {"acceptance_ro": on("VIBE_ACCEPTANCE_RO"), "edge_probes": on("STAGED_EDGE_PROBES"), "lint": on("STAGED_LINT"),
                         "plan": on("STAGED_PLAN"), "diagnostics": on("STAGED_DIAGNOSTICS"),
                         # from 16 Dec (after mistralstaged1): see SLICES, count(), main()
                         "count_ran": on("STAGED_COUNT_RAN"), "backend_slices": on("STAGED_BACKEND_SLICES"),
                         "short_repairs": on("STAGED_SHORT_REPAIRS"), "fresh_repairs": on("STAGED_FRESH_REPAIRS"),
                         "full_failures": on("STAGED_FULL_FAILURES")}
        if s.get("setup"): s["features"] = {k: False for k in s["features"]}
        save(s)
    return s["features"]
F = _features()
for _k in ("count_ran", "backend_slices", "short_repairs", "fresh_repairs", "full_failures"): F.setdefault(_k, False)   # older runs: off
EDGE_PROBES = F["edge_probes"]; os.environ["VIBE_ACCEPTANCE_RO"] = "1" if F["acceptance_ro"] else "0"   # read by vibe-ollama

# ---------------------------------------------------------------- stages
UI_ONLY = {k for k, d in DEC.items() if "ui" in d.get("affects", []) and not set(d.get("affects", [])) & {"api", "data"}}
SCREENS = [
    ("ui-list", "the vocabulary list (route / and /vocabularies) and the app shell",
     ["D40", "E1", "D16", "D18", "D19", "D20", "D23", "D34", "D50", "D58", "D100", "D115", "D118", "D128", "D159", "D163", "D64", "D72", "D60", "D114", "D123", "D167"],
     """- the app shell: sign-in by redirect to Keycloak's login page and the authorisation-code exchange (D40), never a
  username/password form of your own; the header, menu ('Vocabularies', then 'External vocabularies', D210), banner and
  page controls (D115); the role of the signed-in user decides what is shown (D16, D18);
- the list columns exactly as D100 and D159, with the latest-version link (D64, D118);
- the name filter and the date filters (D19, D20): the list refilters as the user types (no button press needed);
- sorting by clicking a column header, with the sort marker, and a click on the active column reversing it (D23, D50, D128, D163);
- paging and the empty state (D34);
- a row action menu on every row, with exactly the actions the role allows (D18, D75)""",
     [("ui_list.feature", None)]),
    ("ui-create", "the create-vocabulary form and the new-version form's upload and validation",
     ["D9", "D10", "D11", "D13", "D14", "D15", "D31", "D32", "D37", "D46", "D47", "D62", "D74", "D76", "D90", "D101", "D109", "D125", "D141", "D161", "D200", "D60", "D72"],
     """- the form routes (D74), required fields (D141) and the field rules and exact messages (D37);
- field errors shown under each field before submit (on leaving the field) and on submit (D62, D101), linked to their
  field for screen readers (aria-describedby) and announced;
- the file chooser: a visible 'Vocabulary file' control that accepts .ttl, the size limit (D15, D76) and the Turtle
  syntax check in the browser before upload (D13, D200);
- the validation report after upload: errors versus warnings, counts, its size limit, deprecated and missing
  reference texts (D10, D11, D14, D47, D90, D109, D125);
- the changelog field on creation (D32), the 409 message on a duplicate name (D161), one alert per event (D114)""",
     [("ui_create.feature", None)]),
    ("ui-details", "the details and history page, downloads, and the new-version form",
     ["D5", "D29", "D33", "D35", "D36", "D64", "D113", "D118", "D180", "D208", "D3", "D60", "D72"],
     """- the details and history page: metadata, the version list newest first, the status of each version (D35, D3, D5);
- download of a version's content (D29);
- the new-version form and where it goes after saving (D33, D113, D180);
- deprecation notices: the warning shown for a deprecated version or one that references deprecated vocabularies (D36, D208);
- the latest-version link (D64, D118)""",
     [("ui_details.feature", None)]),
    ("ui-status", "status changes and role-based behaviour",
     ["D3", "D4", "D6", "D16", "D18", "D36", "D209", "D114", "D60", "D72"],
     """- the status change action from the row action menu and the details page, with the confirmation dialog of D209 and
  the success message (D114);
- the allowed transitions only (D3, D4, D6);
- role-based UI: a viewer does not see write actions; a user without a role gets the 'not authorised' message (D16, D18)""",
     [("ui_status.feature", None)]),
    ("ui-external", "the External vocabularies screen",
     ["D210", "D22", "D41", "D30", "D37", "D56", "D13", "D18", "D209"],
     """- the screen of D210 exactly: route /external-vocabularies, the menu item after 'Vocabularies', the columns, paging
  in name order, the 'Register external vocabulary +' button for an admin, the form at /external-vocabularies/new,
  'Remove' with its confirmation, 'Download' per row, the success messages; a viewer sees neither register nor remove""",
     [("ui_list.feature", "external")]),
    ("ui-a11y", "accessibility and keyboard use of every page",
     ["D75", "D60", "D72", "D177", "D123"],
     """- every page passes an axe check with no violations: labels and accessible names for every control and icon button,
  landmarks, headings in order, contrast;
- keyboard: every action reachable with Tab in a sensible order, menus and dialogs usable with Enter/Escape, focus
  visible and returned after a dialog closes (D75)""",
     [("ui_a11y.feature", None)]),
]
# Backend slices (feature backend_slices). In mistralstaged1 the whole API was one stage: it used both repairs and moved
# on with 36 API scenarios failing, while one screen per stage worked. The API is now built the same way: one group of
# endpoints per stage, each with its own feature files, then the old backend gate over the whole API ("backend").
# The decisions of a slice are the ones its scenarios are tagged with.
SLICES = [
    ("backend-core", "the stack and the rules every operation shares: health, sign-in and roles, content negotiation, error responses",
     ["health.feature", "access.feature", "errors.feature"],
     """- the whole stack: the store, Keycloak, the backend, the proxies, `stack.sh` (up, store-down-up, store-down-down,
  images), smoke.sh; for the UI only the Vue project skeleton (E6, D167) served by nginx on the UI port with the route
  to the API, and a page that signs in through Keycloak (D40);
- health and readiness; authentication, roles and the problem+json answers for every refusal; content negotiation;
- the error format of every error path, including the answers the HTTP server or proxy gives before your code runs"""),
    ("backend-create", "creating a vocabulary: the upload, the Turtle checks and the validation report",
     ["create.feature"], "- every scenario of create.feature: the upload rules, the limits, the validation report, the stored result"),
    ("backend-list", "listing and searching vocabularies", ["list.feature", "search.feature"],
     "- the list (filters, sort, paging, the fields of each entry) and search"),
    ("backend-versions", "versions, status changes and downloads", ["versions.feature"],
     "- new versions, the allowed status changes, the version history, downloads of a version's content"),
    ("backend-external", "external vocabularies", ["external.feature"],
     "- registering, listing, downloading and removing external vocabularies, and how references to them are checked"),
    ("backend-store-down", "behaviour while the store is down", ["store_down.feature"],
     "- the answers, timeouts and recovery when the store is unreachable (`./stack.sh store-down-up`, then `./check.sh store-down`)"),
] if F["backend_slices"] else []
SLC = {x[0]: x for x in SLICES}
def slice_decisions(stage):
    ids = set()
    for f in SLC[stage][2]:
        ids |= set(re.findall(r"@(D\d+|E\d+)\b", (A / "features" / f).read_text()))
    return sorted((k for k in ids if k in DEC and k not in UI_ONLY), key=lambda k: (k[0], int(k[1:])))
STAGES = (["plan"] if F["plan"] else []) + [x[0] for x in SLICES] + ["backend"] + [s[0] for s in SCREENS] + ["final"]
SCR = {s[0]: s for s in SCREENS}

def stage_decisions(stage):
    if stage in SLC: return slice_decisions(stage)
    if stage in ("plan", "backend"): return [k for k, d in DEC.items() if k not in UI_ONLY]
    if stage == "final": return list(DEC)
    return [k for k in SCR[stage][2] if k in DEC]

COMMON = """
### How this build is run (this run's harness)

You write the component in stages. After each stage the harness checks your build itself and sends you what fails;
you then fix it. The stages are: 1. the stack and the whole API{SLICED}; 2. the UI, one screen at a time
(list, create form, details and history, status changes, external vocabularies, accessibility); 3. a final check of
everything. Do only the current stage, and do not break what earlier stages built.

An independent acceptance suite, written by a separate test writer from the same specification, is in acceptance/
(behave + requests + Playwright; see acceptance/README.md). Run it yourself:
- the stack must be up: `cd work && ./stack.sh up` (and `./stack.sh store-down-up` for the store-down scenarios);
- `./check.sh api`, `./check.sh store-down`, `./check.sh ui`, or one UI screen: `./check.sh screen ui_list.feature`
  (from this folder; it prints the pass count and the failing scenarios with their first error).
Rules: do not change anything in acceptance/. The specification wins: if a scenario contradicts input/decisions or the
specs, follow the specification and list the scenario and the decision in BUILD-LOG.md. Treat a failing scenario as a
missing or wrong feature to implement properly, not as a test to satisfy narrowly.

Decision checklist (the harness refuses to finish a stage without it): keep work/DECISION-TESTS.json, a JSON list with
one entry per decision of input/decisions/decisions.json, written as you implement:
  {"id": "D4", "tests": ["backend/src/test/java/.../VersionServiceTest.java", "ui/src/components/__tests__/List.spec.ts"],
   "result": "pass", "note": "..."}
Every decision whose "affects" includes "tests" needs at least one of your own test files in "tests" (a path relative
to work/) that names the decision id (for example in the test name or a comment next to the test that checks it), and
"result" "pass" or "fail" from running it. Decisions without "tests" in "affects" may have "result": "n/a" with a note
saying how the build follows them. Look each decision up in input/decisions when you implement it.

{RO}{LINT}{PLAN}{EDGE}{NOTES}Start-up: the harness starts the stack twice from scratch (`docker compose down -v`, generated .env removed, then
`./stack.sh up`, then down and up again). Both must work on the first try.
Keep tool output short (tail long logs, summarise reports with a small script), and do not re-read files you have
already read unless they changed.
"""
COMMON = COMMON.replace("{SLICED}", ", one group of operations at a time (shared rules and the stack, create, list and search, versions, external vocabularies, store down), then a check of the whole API" if F["backend_slices"] else "")
COMMON = COMMON.replace("{RO}", "acceptance/ is mounted read-only for you; reports go to acceptance/reports.\n" if os.environ.get("VIBE_ACCEPTANCE_RO", "1") != "0" else "")
COMMON = COMMON.replace("{LINT}", """Lint (every stage): `./check.sh lint` runs fast checks of your source. Each finding names the decision and the fix:
an upload slot released in a finally block (D92), problem+json on every error path (D158), the backend health check
on the liveness probe (D152), no root user or unpinned base image in a Dockerfile, no privileged container or Docker
socket mount, and no silenced checks or skipped tests (nosemgrep, eslint-disable, @Disabled, it.skip, broad
@SuppressWarnings) unless DEVIATIONS.md names the file and says why. Errors fail the stage.
""" if F["lint"] else "")
COMMON = COMMON.replace("{PLAN}", """Plan: work/PLAN.md is the plan for this build. When the work departs from it, update PLAN.md in the same change.
""" if F["plan"] else "")
COMMON = COMMON.replace("{NOTES}", """Handover: a session can end at any time and the next one starts without your memory of it. Keep work/NOTES.md
current (under 80 lines): the stage, what works, what is left with the failing scenarios, and anything you learned that
the next session must know (commands, traps, where things are). Update it before you end and whenever you finish a piece.
""" if F["fresh_repairs"] else "")
COMMON = COMMON.replace("{EDGE}", """Server-edge checks (backend and final stages): the harness sends six raw requests to the API port that the HTTP
server or proxy answers before your application code runs: a query with bad percent-encoding, an encoded slash in the
path, an unknown method, TRACE, a URL that is too long and a header that is too large. Each must get the status and the
problem+json body that decisions D67, D158, D166 and D178 ask for. Framework defaults do not do this; configure them.
""" if EDGE_PROBES else "")

PLAN_SECTIONS = ["## Files that change", "## Order of work", "## Risks", "## Proof"]
def prompt_plan():
    text = (G.PIPE / "50-code-writer.md").read_text()
    i = text.index("## Brief for a fresh agent"); brief = text[i:].split("\n---\n")[1].strip().replace("{RUN}", str(R))
    return G.HEADLESS + brief + "\n" + COMMON + f"""
### This stage: 0, the plan (no code yet)
Read input/ (the specs and input/decisions/decisions.json) and write work/PLAN.md, the plan for stage 1 (the stack and
the whole API; the UI comes later, screen by screen). Write no code in this stage. PLAN.md has exactly these sections:
{chr(10).join("- " + h for h in PLAN_SECTIONS)}
"Files that change": every file you will create, one line each with its purpose. "Order of work": numbered steps, the
stack first. "Risks": what is most likely to go wrong (server limits and error formats before the application runs,
timeouts and recovery when the store goes down, concurrency limits) and how you will check it. "Proof": one line per
decision of stage 1 whose "affects" includes "tests": the decision id, the test file that will prove it, and what that
test checks, for example "D92: backend/src/test/java/.../UploadLimitTest.java: a fifth upload gets 503, and a failed
upload frees its slot". The harness checks that every such decision is in Proof. The bar: a developer who never saw
this conversation could build stage 1 from PLAN.md alone. End with a short report.
"""

def prompt_backend():
    text = (G.PIPE / "50-code-writer.md").read_text()
    i = text.index("## Brief for a fresh agent"); brief = text[i:].split("\n---\n")[1].strip().replace("{RUN}", str(R))
    plan = "work/PLAN.md is your plan for this stage (written in stage 0): follow it. " if F["plan"] else ""
    return G.HEADLESS + brief + "\n" + COMMON + plan + """
### This stage: 1, the stack and the whole API

Build everything the brief asks for except the UI screens: the store, Keycloak, the backend with every operation in
scope and the request rules of the decisions, the proxies, `stack.sh` (up, store-down-up, store-down-down, images),
smoke.sh, your own backend tests (mvn verify with JaCoCo). For the UI, create the Vue project skeleton (E6, D167) served
by nginx on the UI port with the route to the API, and a page that signs in through Keycloak (D40); the screens come
in the next stages. Make `./check.sh api` and `./check.sh store-down` pass. Fill DECISION-TESTS.json for every decision
that is not about the UI only. Write BUILD-LOG.md as you go. End with a short report: what works, the acceptance pass
counts, and what is left."""

def prompt_slice(stage):
    _, what, feats, items = SLC[stage]; first = stage == SLICES[0][0]
    plan = "work/PLAN.md is your plan (written in stage 0): follow it. " if F["plan"] else ""
    head = (G.HEADLESS + brief_text() + "\n") if first else (G.HEADLESS + "The current directory holds your build of the vocabulary-manager component (work/), written from the specification in input/, and its build log (work/BUILD-LOG.md). ")
    checks = ", ".join(f"`./check.sh feature {f}`" for f in feats if f != "store_down.feature") or "`./check.sh store-down`"
    return head + COMMON + plan + f"""
### This stage: the API for {what}

Build this part of the API completely, as the decisions say. Read each of these decisions in input/decisions before you
implement it (they are the ones this part's scenarios check): {', '.join(slice_decisions(stage))}. The checklist:
{items}

Check it with {checks} (the stack up; it prints the pass count and every failing scenario with its steps and error).
Write your own backend tests for it (mvn verify with JaCoCo) and add or update the entries of these decisions in
work/DECISION-TESTS.json. {"" if first else "Do not break the parts built before: run `./check.sh api` once at the end. "}Write BUILD-LOG.md as you
go. End with a short report: what works, the pass count, and what is left."""

def brief_text():
    text = (G.PIPE / "50-code-writer.md").read_text()
    i = text.index("## Brief for a fresh agent"); return text[i:].split("\n---\n")[1].strip().replace("{RUN}", str(R))

def prompt_backend_whole():
    return G.HEADLESS + "The current directory holds your build of the vocabulary-manager component (work/), written from the specification in input/. " + COMMON + """
### This stage: the whole API

Every group of operations has been built. The harness now checks the whole API together. Fix what fails below,
complete DECISION-TESTS.json for every decision that is not about the UI only, and end with a short report."""

def prompt_screen(stage):
    _, what, ids, items, feats = SCR[stage]
    checks = ", ".join(f"`./check.sh screen {f}" + (f" {n}" if n else "") + "`" for f, n in feats)
    return G.HEADLESS + "The current directory holds your build of the vocabulary-manager component (work/), written from the specification in input/, and its build log (work/BUILD-LOG.md). " + COMMON + f"""
### This stage: the UI screen for {what}

Implement this screen completely, as the decisions say. Read each of these decisions in input/decisions before you
implement it: {', '.join(ids)}. The checklist for this screen:
{items}

Check it with {checks} (the stack up), add your own UI tests for it (vitest component tests, run in the UI build),
and add or update the entries of these decisions in work/DECISION-TESTS.json. Do not break the API or the screens of
earlier stages: run `./check.sh api` once at the end. Add a short section on this screen to BUILD-LOG.md. End with a
short report: the screen's pass count and anything left failing with the reason."""

def prompt_final():
    return G.HEADLESS + "The current directory holds your build of the vocabulary-manager component (work/), written from the specification in input/. " + COMMON + """
### This stage: the final check

All stages are done. Run the whole acceptance suite (`./check.sh api`, `./check.sh store-down`, `./check.sh ui`), fix
what fails, and complete what the brief's finish line asks for: smoke.sh, mvn verify with JaCoCo, the Trivy scan and
SECURITY-SCAN.md, TRACEABILITY.md, REUSE.md, QUALITY.md, DEVIATIONS.md, BUILD-LOG.md. Complete DECISION-TESTS.json for
every decision. Leave the stack running. End with the final report the brief asks for."""

# ---------------------------------------------------------------- set-up
CHECK_SH = r"""#!/usr/bin/env bash
# ./check.sh api | store-down | ui | feature <API feature file> | screen <feature file> [name filter]   (the stack must be up)
if [ "${1:-}" = lint ]; then cd "$(dirname "$0")" && exec python3 lint.py work lint/semgrep-vm.yaml; fi
cd "$(dirname "$0")/acceptance" || exit 2
mode="${1:-api}"
case "$mode" in
  feature) f="$2"; rep="reports/feature-${f%.feature}.json"; rm -f "$rep"
          API_URL="${API_URL:-http://localhost:8196/v1}" TOKEN_URL="${TOKEN_URL:-http://localhost:8193/realms/simpl/protocol/openid-connect/token}" \
          TOKEN_CLIENT="${TOKEN_CLIENT:-vocabulary-tests}" TOKEN_CLIENT_NOAUD="${TOKEN_CLIENT_NOAUD:-vocabulary-tests-noaud}" \
          TOKEN_CLIENT_SHORT="${TOKEN_CLIENT_SHORT:-vocabulary-tests-short}" \
          TOKEN_URL_OTHER="${TOKEN_URL_OTHER:-http://localhost:8193/realms/simpl-other/protocol/openid-connect/token}" \
          .venv/bin/behave features/"$f" --tags='~@ui' --tags='~@wip' --tags='~@store_down' -f json -o "$rep" >/dev/null 2>&1
          python3 ../summary.py "$rep";;
  screen) f="$2"; rep="reports/screen-${f%.feature}.json"; rm -f "$rep"
          args=(features/"$f" --tags=@ui -f json -o "$rep"); [ -n "${3:-}" ] && args+=(-n "$3")
          .venv/bin/behave "${args[@]}" >/dev/null 2>&1; python3 ../summary.py "$rep";;
  *) ./run.sh "$mode" >/dev/null 2>&1; python3 ../summary.py "reports/$mode.json";;
esac
"""
SUMMARY_PY = r'''import json, sys
p = sys.argv[1]
try: data = json.load(open(p))
except Exception as e: print(f"no report {p}: {e}"); sys.exit(0)
ok = bad = 0; fails = []
for f in data:
    for el in f.get("elements", []):
        if el.get("type") == "background": continue
        steps = el.get("steps", []); failed = [s for s in steps if s.get("result", {}).get("status") not in ("passed",)]
        if el.get("status") == "passed": ok += 1; continue
        bad += 1; s = failed[0] if failed else {}
        msg = s.get("result", {}).get("error_message") or s.get("result", {}).get("status") or el.get("status")
        if isinstance(msg, list): msg = " ".join(msg)
        fails.append(f"- {f['name']} / {el['name']}\n    step: {s.get('keyword','')}{s.get('name','')}\n    error: {str(msg).strip()[:400]}")
print(f"{p}: {ok} passed, {bad} not passed")
print("\n".join(fails[:60]))
if len(fails) > 60: print(f"... and {len(fails) - 60} more")
'''
# full_failures: scenarios that did not run (excluded by tag) are not counted, and each failure shows its steps (the
# request and the expected answer) and the whole error (the actual answer), not just the first 400 characters.
SUMMARY_FULL_PY = r'''import json, sys
p = sys.argv[1]
try: data = json.load(open(p))
except Exception as e: print(f"no report {p}: {e}"); sys.exit(0)
ok = bad = 0; fails = []
for f in data:
    for el in f.get("elements", []):
        if el.get("type") == "background" or el.get("status") == "skipped": continue
        steps = el.get("steps", [])
        if el.get("status") == "passed": ok += 1; continue
        bad += 1; lines = []; then = False
        for s in steps:
            r = s.get("result", {}); stt = r.get("status", "not run")
            then |= s.get("keyword", "").strip() == "Then"
            if then and stt == "passed": continue   # the request and the failing check; passed checks left out
            mark = {"passed": "  ok ", "failed": "  FAIL"}.get(stt, "  -- ")
            lines.append(f"{mark} {s.get('keyword','').strip()} {s.get('name','')}")
            for row in (s.get("table") or {}).get("rows", [])[:8]: lines.append("        | " + " | ".join(row) + " |")
            if s.get("text"): lines.append("        " + str(s["text"])[:300].replace("\n", "\n        "))
            if stt not in ("passed",):
                msg = r.get("error_message") or stt
                if isinstance(msg, list): msg = " ".join(msg)
                lines.append("        error: " + str(msg).strip()[:1500].replace("\n", "\n        ")); break
        fails.append(f"- {f['name']} / {el['name']} ({el.get('location','')})\n" + "\n".join(lines))
print(f"{p}: {ok} passed, {bad} not passed (scenarios excluded by tag are not counted)")
print("\n".join(fails))
'''
def fingerprint():
    return subprocess.run(r"find features load run.sh -type f -exec sha256sum {} \; | sort -k2", shell=True, cwd=A, capture_output=True, text=True).stdout

def setup():
    s = st()
    if s.get("setup"): return
    if A.exists(): shutil.rmtree(A)
    shutil.copytree(SUITE, A, ignore=shutil.ignore_patterns(".venv", "reports", "__pycache__", "COVERAGE.md"))
    (A / "reports").mkdir()
    ef = A / "features/environment.py"; t = ef.read_text(); old = '    context.tokens.pop("short", None)\n'
    assert t.count(old) == 1   # the suite caches tokens for the whole run; tokens live 300 s (renew them every 240 s)
    ef.write_text(t.replace(old, old + '    if time.time() - getattr(context, "tokens_at", 0) > 240:\n'
                            '        context.tokens.clear(); context.tokens_at = time.time()\n'))
    subprocess.run(f"python3 -m venv .venv && .venv/bin/pip install -q --upgrade pip && .venv/bin/pip install -q playwright==1.63.0 -r requirements.txt",
                   shell=True, cwd=A, check=True, timeout=1200)
    (B / "check.sh").write_text(CHECK_SH); (B / "check.sh").chmod(0o755); (B / "summary.py").write_text(SUMMARY_FULL_PY if F["full_failures"] else SUMMARY_PY)
    if F["lint"]:   # the agent's copy; the gate runs the harness's own copy
        shutil.copy("/root/bin/staged-lint.py", B / "lint.py"); (B / "lint").mkdir(exist_ok=True)
        shutil.copy("/root/bin/lint/semgrep-vm.yaml", B / "lint/semgrep-vm.yaml")
    H.mkdir(parents=True, exist_ok=True); (H / "acceptance-suite.sha256").write_text(fingerprint())
    s["setup"] = True; save(s); log("set-up done: acceptance suite in build/acceptance (fingerprinted), check.sh")

# ---------------------------------------------------------------- checks
ENV = {**os.environ, "PLAYWRIGHT_BROWSERS_PATH": "/opt/pw-browsers"}
def sh(cmd, cwd, t=1800, keep=1500):
    try: r = subprocess.run(cmd, shell=True, cwd=cwd, env=ENV, capture_output=True, text=True, timeout=t); return r.returncode, (r.stdout + r.stderr)[-keep:]
    except subprocess.TimeoutExpired: return -9, "timeout"
def http(url, token=None, data=None):
    import urllib.request
    try:
        req = urllib.request.Request(url, data=data, headers={"Authorization": f"Bearer {token}"} if token else {})
        h = urllib.request.build_opener(urllib.request.ProxyHandler({})); r = h.open(req, timeout=20); return r.status, r.read()
    except Exception as e: return getattr(e, "code", -1), str(e).encode()
def token():
    import urllib.parse
    c, b = http("http://localhost:8193/realms/simpl/protocol/openid-connect/token", data=urllib.parse.urlencode(
        {"grant_type": "password", "client_id": "vocabulary-tests", "username": "ga-admin", "password": "Password1!"}).encode())
    try: return json.loads(b)["access_token"]
    except Exception: return None
def probe():
    # Right after "healthy" the API can still answer 401 to a valid token for a few seconds (mistralstaged1, gate 3):
    # retry for up to 90 s and record the wait, so a short warm-up is not reported as a failed start.
    t0 = time.time(); a = None
    while True:
        t = token(); a = http("http://localhost:8196/v1/vocabularies", t)[0] if t else None
        if a == 200 or time.time() - t0 > 90: break
        time.sleep(5)
    return {"token": bool(t), "api_list": a, "api_wait_s": round(time.time() - t0), "ui": http("http://localhost:4433/")[0]}
def container_logs():
    """The end of the log of every container that is not running and healthy: the cause, not just the symptom."""
    r = subprocess.run(["docker", "ps", "-a", "--filter", "label=com.docker.compose.project=vm-factory-run14", "--format", "{{.Names}}\t{{.Status}}"],
                       capture_output=True, text=True); out = ""
    for line in r.stdout.splitlines():
        name, status = (line.split("\t") + [""])[:2]
        if "healthy" in status and "unhealthy" not in status: continue
        if status.startswith("Up") and "health" not in status: continue
        lg = subprocess.run(["docker", "logs", "--tail", "40", name], capture_output=True, text=True)
        hc = subprocess.run(["docker", "inspect", "--format", "{{if .State.Health}}{{range .State.Health.Log}}{{.Output}}{{end}}{{end}}", name], capture_output=True, text=True)
        out += f"\n    container {name} ({status}), last log lines:\n      " + "\n      ".join((lg.stdout + lg.stderr).strip().splitlines()[-40:])
        if hc.stdout.strip(): out += f"\n    its health check said: {hc.stdout.strip()[-400:]}"
    return out
def lint():
    """The harness's own copy of the lint check. Returns (errors, text)."""
    rc, out = sh(f"python3 /root/bin/staged-lint.py {W} /root/bin/lint/semgrep-vm.yaml", B, 900, 60000)
    m = re.search(r"lint: (\d+) errors", out); return (int(m[1]) if m else 1), out
def plan_check():
    """PLAN.md has the four sections, and its Proof section names every stage-1 decision that needs tests."""
    p = W / "PLAN.md"
    if not p.exists(): return ["work/PLAN.md is missing"]
    t = p.read_text(errors="ignore"); bad = [f"section '{h}' is missing" for h in PLAN_SECTIONS if h not in t]
    proof = t.split("## Proof", 1)[1] if "## Proof" in t else ""
    need = [k for k in stage_decisions("plan") if "tests" in DEC[k].get("affects", []) and DEC[k].get("status") != "withdrawn"]
    miss = [k for k in need if not re.search(rf"\b{re.escape(k)}\b", proof)]
    if miss: bad.append(f"{len(miss)} of {len(need)} stage-1 decisions that need tests are not in Proof: {', '.join(miss[:60])}")
    return bad
def startup_check():
    """Two starts from scratch. Returns (ok, evidence)."""
    ev = []; ok = True
    for n in (1, 2):
        Q.stack_down()
        # A container with the stack's name but outside the compose project (left by an agent stopped mid-start) blocked
        # both starts of ui-create gate 1 with a name conflict: remove anything named like the stack first.
        subprocess.run("docker ps -aq --filter name=^vm-factory-run14- | xargs -r docker rm -f", shell=True, capture_output=True, timeout=120)
        if n == 1:
            # only the generated .env: a template (.env.example, .sample, .template, .dist) is source and stays
            # (deleting it broke nanostaged1's three backend-core gates, 19 Dec: its stack.sh copies .env.example)
            for f in W.glob(".env*"):
                if f.is_file() and not re.search(r"\.(example|sample|template|dist|tmpl)$", f.name): f.unlink()
        rc, out = sh("bash stack.sh up", W)
        time.sleep(5); p = probe()
        good = rc == 0 and p["token"] and p["api_list"] == 200 and p["ui"] == 200
        ev.append(f"start {n} from scratch: stack.sh up exit {rc}, token {p['token']}, GET /v1/vocabularies {p['api_list']} after {p['api_wait_s']} s, UI {p['ui']}"
                  + ("" if good else f"\n    output: {out[-700:]}" + (container_logs() if F["diagnostics"] else "")))
        ok &= good
    rc, out = sh("bash stack.sh store-down-up", W, 600); sd = http("http://localhost:8199/v1/vocabularies", token())[0]
    ev.append(f"store-down backend: stack.sh store-down-up exit {rc}, GET on 8199 -> {sd}" + ("" if rc == 0 else f"\n    output: {out[-400:]}"))
    ok &= rc == 0
    return ok, ev
def raw(method, path, headers=None, port=8196):
    """One raw request (the path is sent as written). Returns (status, content type, Allow header)."""
    import http.client
    try:
        c = http.client.HTTPConnection("localhost", port, timeout=20); c.putrequest(method, path, skip_accept_encoding=True)
        for k, v in (headers or {}).items(): c.putheader(k, v)
        c.endheaders(); r = c.getresponse(); r.read()
        return r.status, (r.getheader("Content-Type") or "").split(";")[0].strip(), r.getheader("Allow")
    except Exception as e: return -1, type(e).__name__, None
def edge_probes():
    """Answers the HTTP server or proxy gives before the application runs. These failed in most earlier builds
    (COMPARISON.md, 'The hardest scenarios'). Returns a list of (ok, line)."""
    t = token(); auth = {"Authorization": f"Bearer {t}"} if t else {}; P = "application/problem+json"
    cases = [  # (label, decisions, method, path, headers, expected status, needs Allow)
        ("query with bad percent-encoding", "D158", "GET", "/v1/vocabularies?q=%zz", auth, 400, False),
        ("encoded slash in the path, no token", "D67", "GET", "/v1/vocabularies/a%2Fb", {}, 400, False),
        ("unknown method QUERY", "D67", "QUERY", "/v1/vocabularies", auth, 405, False),
        ("TRACE on a declared path", "D166, D178", "TRACE", "/v1/vocabularies", auth, 405, True),
        ("URL of 100 000 characters", "D158, D178", "GET", "/v1/vocabularies?q=" + "a" * 100000, auth, 414, False),
        ("header of 100 000 bytes", "D158, D178", "GET", "/v1/vocabularies", {**auth, "X-Big": "a" * 100000}, 431, False)]
    out = []
    for label, dec, m, path, h, want, allow in cases:
        s, ct, al = raw(m, path, h)
        ok = s == want and ct == P and (al is not None or not allow)
        out.append((ok, f"{label} ({dec}): expected {want} {P}{' with Allow' if allow else ''}; got {s} {ct or 'no content type'}"
                         + (f", Allow {al}" if allow else "")))
    return out
# Scenarios that cannot pass against any build: defects in DeepSeek's suite itself, verified by reading the step code.
# versions.feature:134 and :181 use 'I submit a new version request to "{path}" with', whose function lacks the path
# argument (steps.py:777, TypeError before any request). They are left out of the gate counts, like tag-excluded ones.
SUITE_BUGS = {"features/versions.feature:134", "features/versions.feature:181"}
def count(rep):
    """Q.count, but with count_ran the scenarios excluded by tag (status skipped) are left out. In mistralstaged1 the
    API run counted the 55 UI and store-down scenarios it never runs as failing: 220 of 296 was 220 of 239, and the
    backend gate's limit (3% of 296 failing) could not be met."""
    if not F["count_ran"]: return Q.count(rep)
    try: data = json.loads(rep.read_text() or "[]")
    except Exception: return None
    res = {"passed": 0, "failed": 0, "other": 0, "skipped": 0}
    for f in data:
        for e in f.get("elements", []):
            if e.get("type") == "background": continue
            if e.get("location") in SUITE_BUGS: res["skipped"] += 1; continue
            k = e.get("status"); res[k if k in ("passed", "failed", "skipped") else "other"] += 1
    return res
def suite(mode, feat=None, name=None):
    if mode == "feature":
        rc, out = sh(f"bash check.sh feature {feat}", B, 2400, 60000); rep = A / f"reports/feature-{feat[:-8]}.json"
    elif mode == "screen":
        rc, out = sh(f"bash check.sh screen {feat} {name or ''}", B, 2400, 60000); rep = A / f"reports/screen-{feat[:-8]}.json"
    else:
        rc, out = sh(f"bash check.sh {mode}", B, 3600, 60000); rep = A / f"reports/{mode}.json"
    shutil.copy(rep, H / f"{STAGE}-{rep.name}") if rep.exists() else None
    c = count(rep) if rep.exists() else None   # from the report itself: the printed count line can be cut off
    p, f = (c["passed"], c["failed"] + c["other"]) if c else (0, 10**6)   # no report: count as failing
    return p, f, out
def checklist(stage):
    """Missing or unsupported decision entries for the stage."""
    p = W / "DECISION-TESTS.json"
    try: entries = {e["id"]: e for e in json.loads(p.read_text()) if isinstance(e, dict) and "id" in e}
    except Exception as e: return [f"work/DECISION-TESTS.json missing or not valid JSON ({e})"], 0
    bad = []
    for k in stage_decisions(stage):
        d = DEC[k]
        if d.get("status") == "withdrawn": continue
        e = entries.get(k)
        if not e: bad.append(f"{k}: no entry"); continue
        if "tests" not in d.get("affects", []):
            if not e.get("result"): bad.append(f"{k}: no result")
            continue
        refs = [t for t in e.get("tests") or [] if isinstance(t, str)]
        good = []
        for t in refs:
            f = W / t.split("::")[0].split("#")[0]
            try:
                if f.is_file() and re.search(rf"\b{re.escape(k)}\b", f.read_text(errors="ignore")): good.append(t)
            except Exception: pass
        if not good: bad.append(f"{k}: no test file in work/ that names {k}" + (f" (listed: {', '.join(refs[:3])})" if refs else ""))
        elif e.get("result") not in ("pass", "fail"): bad.append(f"{k}: result must be pass or fail")
    return bad, len(stage_decisions(stage))

def docker_up():
    """Stop the run if Docker is down. On 16 December a container restart left dockerd stopped; the agent started its own
    inside its sandbox (gone when the agent ends) and every gate failed for that reason, not because of the build."""
    if subprocess.run(["docker", "info"], capture_output=True).returncode:
        log("STOP: Docker is not running (start dockerd, then relaunch; the run resumes)"); sys.exit(3)

OUTMAX = 30000 if F["full_failures"] else 8000
def gate(stage):
    """Run the stage's checks. Returns (passed, report text, numbers)."""
    global STAGE; STAGE = stage
    docker_up()
    if stage == "plan":
        bad = plan_check(); res = {"plan_problems": len(bad)}
        return not bad, "Plan check (work/PLAN.md): " + ("complete" if not bad else "\n" + "\n".join(f"- {b}" for b in bad)), res
    with Q.docker_lock():
        ok_start, ev = startup_check()
        res = {"startup": ok_start}; parts = ["Start-up check (two starts from scratch):"] + [f"- {e}" for e in ev]
        if stage in SLC:
            fails = 0; feats = SLC[stage][2]
            for f in feats:
                if f == "store_down.feature": p, fl, out = suite("store-down"); res["store-down"] = (p, fl)
                else: p, fl, out = suite("feature", f); res[f] = (p, fl)
                fails += fl; parts.append(f"\nAcceptance {f}:\n{out[:OUTMAX]}")
            ran = sum(sum(v) for k, v in res.items() if k in feats or k == "store-down")
            ui_ok = fails <= max(1, int(0.03 * ran))
            if stage != SLICES[0][0]:
                p, f, out = suite("api"); res["api"] = (p, f); prev = st().get("api_best") or (0, 0)
                api_ok = p >= prev[0] - 2
                parts.append(f"\nAPI regression check: {p} passed (best so far: {prev[0]})" + ("" if api_ok else f"\n{out[:OUTMAX]}"))
            else: api_ok = True
            if EDGE_PROBES and stage == SLICES[0][0]:
                ep = edge_probes(); res["edge_probes_failed"] = sum(not ok for ok, _ in ep); api_ok &= res["edge_probes_failed"] == 0
                parts.append("\nServer-edge checks (answers given before the application runs; see decisions D67, D158, D166, D178):\n"
                             + "\n".join(f"- {'ok' if ok else 'FAIL'}: {line}" for ok, line in ep))
        elif stage in ("backend", "final"):
            modes = ["api", "store-down"] + (["ui"] if stage == "final" else [])
            for m in modes:
                p, f, out = suite(m); res[m] = (p, f); parts.append(f"\nAcceptance {m}:\n{out[:OUTMAX]}")
            api_ok = res["api"][1] <= max(3, int(0.03 * sum(res["api"]))) and res["store-down"][1] == 0
            ui_ok = stage != "final" or res["ui"][1] <= 3
            if EDGE_PROBES:
                ep = edge_probes(); res["edge_probes_failed"] = sum(not ok for ok, _ in ep); api_ok &= res["edge_probes_failed"] == 0
                parts.append("\nServer-edge checks (answers given before the application runs; see decisions D67, D158, D166, D178):\n"
                             + "\n".join(f"- {'ok' if ok else 'FAIL'}: {line}" for ok, line in ep))
        else:
            fails = 0
            for f, n in SCR[stage][4]:
                p, fl, out = suite("screen", f, n); res[f + (f" ({n})" if n else "")] = (p, fl); fails += fl
                parts.append(f"\nAcceptance screen {f}{' ' + n if n else ''}:\n{out[:OUTMAX]}")
            p, f, out = suite("api"); res["api"] = (p, f)
            base = st().get("api_after_backend") or (p, f)
            api_ok = p >= base[0] - 2; ui_ok = fails == 0
            parts.append(f"\nAPI regression check: {p} passed (after the backend stage: {base[0]})" + ("" if api_ok else f"\n{out[-3000:]}"))
        lint_ok = True
        if F["lint"]:
            le, lout = lint(); res["lint_errors"] = le; lint_ok = le == 0
            parts.append(f"\nLint (./check.sh lint):\n{lout[-6000:]}")
        if F["plan"] and stage in ("backend", "final"):
            pb = plan_check(); res["plan_problems"] = len(pb); lint_ok &= not pb
            parts.append("\nPlan (work/PLAN.md, kept in step with the build): " + ("complete" if not pb else "\n" + "\n".join(f"- {b}" for b in pb)))
        bad, n = checklist(stage); res["checklist_missing"] = len(bad); res["checklist_size"] = n
        parts.append(f"\nDecision checklist for this stage ({n} decisions): " + ("complete" if not bad else f"{len(bad)} problems:\n" + "\n".join(f"- {b}" for b in bad[:80])))
    passed = ok_start and api_ok and ui_ok and lint_ok and not bad
    return passed, "\n".join(parts), res

# ---------------------------------------------------------------- main
REPAIRS = {"plan": 1, "backend": 2, "final": 1}
if F["short_repairs"]:   # more, shorter repairs: a short session resends a small context, and a stuck one ends sooner
    REPAIRS.update({"backend": 4, "final": 2, **{x[0]: 3 for x in SLICES}})
def agent_hours(stage, repair):
    if F["short_repairs"] and repair: return 0.5
    if stage in SLC: return 1.5
    if stage == "backend" and SLICES: return 1
    return {"plan": 1, "backend": 4, "final": 4}.get(stage, 2)
def first_prompt(stage):
    os.environ["TRACE_NOTE"] = "1" if stage == "final" else "0"   # traceability check in the definition of done: final stage only
    if stage in SLC: return prompt_slice(stage)
    if stage == "backend" and SLICES: return prompt_backend_whole()
    return {"plan": prompt_plan, "backend": prompt_backend, "final": prompt_final}.get(stage, lambda: prompt_screen(stage))()
def main():
    log(f"staged run {RUN}: model {MODEL}, effort {EFFORT}, usage {G.usage()}")
    docker_up()
    setup()
    for stage in STAGES:
        s = st(); ss = s.setdefault("stages", {}).setdefault(stage, {}); save(s)
        if ss.get("done"): continue
        G.MAX_AGENT_S = agent_hours(stage, False) * 3600
        if not ss.get("agent_done"):
            if ss.get("started"):
                p = G.HEADLESS + f"Your session was interrupted (a machine restart or a harness restart); the stack may be down. Continue the current stage ({stage}) where you stopped and finish it as asked."
                lab = f"{stage}-resume{ss.get('resumes', 0) + 1}"; ss["resumes"] = ss.get("resumes", 0) + 1; sid = ss.get("session")
            else:
                p = first_prompt(stage)
                lab, sid = stage, None
            ss["started"] = True; save(s)
            log(f"{stage}: agent ({lab})")
            out, stop = G.run_until_done(p, lab, resume=sid)
            s = st(); ss = s["stages"][stage]; ss["session"] = (out or {}).get("session_id") or G.session_of(lab) or sid
            if stop == "month": log(f"STOP: weekly allowance cap reached during {stage}"); s["stopped"] = "cap"; save(s); return judge_all()
            ss["agent_done"] = True; ss["rounds"] = 0; save(s)
        while True:
            s = st(); ss = s["stages"][stage]
            passed, report, res = gate(stage); ss.setdefault("gates", []).append(res); save(s)
            (R / "logs" / f"gate-{stage}-{len(ss['gates'])}.md").write_text(report)
            log(f"{stage}: gate {len(ss['gates'])}: {'PASSED' if passed else 'failed'} {json.dumps(res)}")
            if stage == "backend": s["api_after_backend"] = res.get("api"); save(s)
            if res.get("api") and res["api"][0] > (s.get("api_best") or (0, 0))[0]: s["api_best"] = res["api"]; save(s)
            if stage == "plan" and not passed and ss.get("rounds", 0) >= REPAIRS["plan"]: log("plan: incomplete after the repair; going on with it")
            if passed or ss.get("rounds", 0) >= REPAIRS.get(stage, 1): break
            ss["rounds"] = ss.get("rounds", 0) + 1; save(s)   # one state object throughout (a reload here lost the count)
            G.MAX_AGENT_S = agent_hours(stage, True) * 3600
            if F["fresh_repairs"]:
                # A new session per repair: the old one carried hours of context into every turn (212 M input tokens by
                # the 75% stop). The handover is work/NOTES.md, the stage's task and the failures.
                fix = (first_prompt(stage) + "\n\n### This session: a repair\nAn earlier session built this stage; the harness "
                       "checked it and the checks below fail. Read work/NOTES.md (if there is one) and the end of work/BUILD-LOG.md first, then fix "
                       "the build (not the acceptance suite), rerun the failing checks yourself, update NOTES.md and end with a "
                       "short report.\n\n" + report[:60000])
                out, stop = G.run_until_done(fix, f"{stage}-fix{ss['rounds']}")
                s = st(); ss = s["stages"][stage]; ss.setdefault("repair_sessions", []).append((out or {}).get("session_id") or G.session_of(f"{stage}-fix{ss['rounds']}")); save(s)
            else:
                fix = G.HEADLESS + f"The harness checked stage '{stage}' of your build and these checks fail. Fix the build (not the acceptance suite), rerun the checks yourself, and end with a short report.\n\n" + report[-24000:]
                if not ss.get("session"): ss["session"] = G.session_of(stage); save(s)
                out, stop = G.run_until_done(fix, f"{stage}-fix{ss['rounds']}", resume=ss.get("session"))
                s = st(); ss = s["stages"][stage]; ss["session"] = (out or {}).get("session_id") or ss.get("session"); save(s)
            if stop == "month": log(f"STOP: weekly allowance cap reached during {stage} repair"); s["stopped"] = "cap"; save(s); return judge_all()
        s = st(); s["stages"][stage]["done"] = True; save(s); log(f"{stage}: done")
    judge_all()

def judge_all():
    same = fingerprint() == (H / "acceptance-suite.sha256").read_text(); log(f"acceptance suite unchanged: {same}")
    s = st()
    if s.get("judged"): return
    with Q.docker_lock():
        Q.stack_down(); w = R / "tests/work"
        if not (w / "run.sh").exists():
            shutil.copytree(Q.JUDGE, w, dirs_exist_ok=True, ignore=shutil.ignore_patterns(".venv", "reports"))
            (w / ".venv").unlink(missing_ok=True); (w / ".venv").symlink_to(Q.JUDGE / ".venv")
        log("judging with the held-out run-14 suite: stack up, API, store-down")
        r = Q.factory("run", "vocabulary-manager", RUN, "--only", "stack,suite,store_down", timeout=7000)
        if r.returncode: log(f"orchestrator steps returned {r.returncode}: {r.stdout[-500:]} {r.stderr[-500:]}")
        log("UI suite"); subprocess.run(["bash", "run.sh", "ui"], cwd=w, env=ENV, capture_output=True, timeout=5400)
        out = {k: Q.count(w / f"reports/{k}.json") for k in ("api", "store-down", "ui")}; out["suite_unchanged"] = same
        (R / "judge-results.json").write_text(json.dumps(out, indent=1)); log(f"RESULT run-14 (held out): {json.dumps(out)}")
        Q.stack_down()
    subprocess.run(["python3", "/root/bin/rejudge.py", "dssuite1", RUN], cwd=RUNS, env={**ENV, "TOKEN_REFRESH": "1"}, stdout=open(G.LOG, "a"), stderr=subprocess.STDOUT)
    t = subprocess.run(["python3", "/root/bin/trace-check.py", "--run-tests", RUN], capture_output=True, text=True, timeout=600); log(f"traceability: {t.stdout.strip()[-400:]}")
    try:   # mutation testing of each decision's linked code (user, 19 Dec)
        m = subprocess.run(["python3", "/root/bin/decision-mutation.py", RUN], capture_output=True, text=True, timeout=3700); log(f"decision mutation: {m.stdout.strip()[-400:]}")
    except subprocess.TimeoutExpired: log("decision mutation: timed out")
    s = st(); s["judged"] = True; save(s); log("done")

STAGE = "setup"
if __name__ == "__main__":
    main()
