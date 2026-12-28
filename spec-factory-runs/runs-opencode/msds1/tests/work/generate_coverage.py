import json
import re
from collections import defaultdict
from pathlib import Path


ROOT = Path(__file__).resolve().parent
INPUT = ROOT.parent / "input"
ids = json.loads((INPUT / "ids.json").read_text())
decisions = json.loads((INPUT / "decisions" / "decisions.json").read_text())
rules = json.loads((INPUT / "rules.json").read_text())
features = json.loads((ROOT / "reports" / "dry-run.json").read_text())

scenario_tags = defaultdict(list)
feature_counts = {}
tag_scenarios = defaultdict(set)
for feature in features:
    feature_name = Path(feature["location"]).name.split(":")[0] if "location" in feature else feature["name"]
    feature_counts[feature_name] = len(feature["elements"])
    for index, scenario in enumerate(feature["elements"]):
        identity = (feature["name"], index)
        base_name = re.sub(r"\s+-- @\d+\.\d+\s*$", "", scenario["name"])
        filename = Path(scenario["location"]).name.split(":")[0]
        reference = f"{filename}: {base_name}"
        for tag in scenario["tags"] + feature.get("tags", []):
            if reference not in scenario_tags[tag]:
                scenario_tags[tag].append(reference)
            tag_scenarios[tag].add(identity)


def references(tag):
    return "<br>".join(scenario_tags.get(tag, []))


load_coverage = {
    "Q1": "load/locustfile.py: ReadUser, WriteUser and LargeUser tasks; reports/load.json per-operation p50, p95, p99 and error rate",
    "Q4": "load/locustfile.py ensure_state and ThroughputShape: 1000 vocabularies, 20 versions, 20 concurrent users",
    "D99": "load/locustfile.py ThroughputShape: 10 KB seed files, 60 s warm-up, 300 s at 20 reads/s and 1 write/s",
    "D136": "load/locustfile.py write_report: a separate p95 target and result for every operation",
    "D183": "load/locustfile.py TokenProvider and WriteUser: fresh tokens when needed and no write retry",
    "D188": "load/locustfile.py list_vocabularies: unfiltered paged list against the seeded store",
}

reasons = {
    "D2": "CDM snapshot and model tracing are build inputs and documents, not HTTP behavior.",
    "D13": "UI only; browser upload validation is added in step 60.",
    "D18": "UI only; hidden actions and direct-route errors are added in step 60.",
    "D32": "UI only; the creation form and its fixed changelog are added in step 60.",
    "D34": "UI only; list paging and empty states are added in step 60.",
    "D35": "UI only; the details and history screen is added in step 60.",
    "D36": "UI only; deprecation icons, banners and links are added in step 60.",
    "D45": "Pull-only architecture. There is no event operation or broker to exercise in this HTTP suite.",
    "D50": "UI only; sort-column click behavior is added in step 60.",
    "D60": "UI only; labels, dates and dialog texts are added in step 60.",
    "D61": "Inventory scope only. SIMPL-28680 is outside this build and has no live criterion.",
    "E3": "Fuseki and dataset configuration are internal. Store-down HTTP behavior is covered by D44 scenarios.",
    "D62": "UI only; Submit behavior with field errors is added in step 60.",
    "D64": "UI only; latest ACTIVE version links are added in step 60.",
    "D72": "UI only; form, list and error texts are added in step 60.",
    "D74": "UI only; form routes are added in step 60.",
    "D75": "UI only; accessible roles and names are added in step 60.",
    "D80": "Log content is not exposed by the HTTP API and needs log inspection.",
    "D81": "Withdrawn by D82. There is no independent behavior to test.",
    "Q3": "Backup, restore, RTO and RPO need store and host operations outside this HTTP suite. Availability is not measured under D191.",
    "Q5": "Line and branch coverage, image scans and store-query counts need build and store inspection in step 70.",
    "Q6": "UI accessibility and keyboard checks are added in step 60.",
    "E6": "Reuse and library choices are build inspection items, not runtime API behavior.",
    "D83": "Store users and network placement are deployment configuration, not exposed API behavior.",
    "D85": "SPARQL LIMIT, OFFSET and query counts need store or code inspection.",
    "D87": "Model, SHACL and decided-contract deliverables are build inspection items.",
    "D88": "Realm-key refetch timing needs identity-provider fault injection assigned to code unit tests by D44.",
    "D89": "Restore behavior and schedules need operational store tests outside this HTTP suite.",
    "D90": "UI only; validation-report semantics are added in step 60.",
    "D93": "The request-validator implementation and its contract comparison are build inspection items.",
    "D94": "Named library choices are code and reuse-record inspection items.",
    "D95": "Formatter, lint and component-test checks belong to the build finish line.",
    "D96": "Structured log fields are not exposed by the HTTP API and need log inspection.",
    "D97": "CDM, licence and glossary deliverables are build inspection items.",
    "D98": "Container network and resource hardening is deployment configuration.",
    "D100": "UI only; list columns are added in step 60.",
    "D101": "UI only; Submit error behavior is added in step 60.",
    "D102": "Two-instance deployment is a stack finish-line check. API concurrency outcomes are covered under D43 and D82.",
    "D104": "The exception class model is code structure, not black-box behavior.",
    "D105": "Log shipping and the excluded log library are build and operations inspection items.",
    "D106": "The RDF storage location is internal. Exact downloaded bytes are tested under D29.",
    "D107": "Absent host ports are deployment configuration and need stack inspection.",
    "D109": "UI only; singular and plural report counts are added in step 60.",
    "D113": "UI only; navigation after a new version is added in step 60.",
    "D114": "UI only; alert count and content are added in step 60.",
    "D115": "UI only; page controls and banner role are added in step 60.",
    "D117": "CDM findings and logical-model differences are documentation items.",
    "D118": "UI only; the latest ACTIVE version link is added in step 60.",
    "D120": "Management-port networking is deployment configuration.",
    "D123": "UI response headers and browser CSP behavior belong to step 60.",
    "D124": "External registration checks syntax only and returns the original bytes, so the base IRI has no observable API output.",
    "D129": "Unknown-key behavior after a failed fetch needs identity-provider fault injection assigned to unit tests.",
    "D131": "The stack start command is an operational finish-line check, not an API scenario.",
    "D135": "Interface count is code structure, not black-box behavior.",
    "D141": "UI only; required-field markers are added in step 60.",
    "D152": "Container liveness is a deployment probe. The public readiness behavior is covered under D44.",
    "D156": "Compaction and its schedule are operational store tasks outside this HTTP suite.",
    "D157": "Conditional-write backoff is internal timing. The external concurrency outcomes are covered under D43 and D82.",
    "D159": "UI only; the Latest version column is added in step 60.",
    "D161": "UI only; conflict alerts on forms are added in step 60.",
    "D163": "UI only; version selection and sort markers are added in step 60.",
    "D167": "UI library choice is a build inspection item and browser work belongs to step 60.",
    "D170": "Proving that a refused upload body was not read needs server instrumentation. The slot 503 itself is tested under D92.",
    "D173": "Logs from every container need log inspection and are not HTTP response data.",
    "D174": "Parallel first key fetches need identity-provider fault injection assigned to unit tests.",
    "D175": "Image vulnerability thresholds are step 70 security-scan items.",
    "D176": "Receipt cleanup is internal retention behavior with no API read and needs store inspection.",
    "D177": "UI only; free UI texts and the empty state are added in step 60.",
    "D180": "UI only; the route after a new version is added in step 60.",
    "D185": "TLS, encryption at rest, token-failure limiting and alerting are explicit platform deviations.",
    "D186": "The threat model and alert path are documentation and platform items.",
    "D187": "The deviation register is a build deliverable, not runtime behavior.",
    "D189": "Two or more instances are verified by the deployment finish line, not by a single-base-URL scenario.",
    "D190": "Proxy and management-port behavior is checked by smoke.sh through the proxy, not by API_URL scenarios.",
    "D191": "Availability needs production monitoring and is explicitly not measured in a factory build.",
    "D193": "Compaction permissions are internal store configuration.",
    "D194": "SHA-256 is an internal implementation choice. The observable identical-version conflict is tested under D46.",
    "D200": "UI only; browser and server parser differences are added in step 60.",
    "D201": "Store 401 and 403 responses need store-credential fault injection not provided by the build profile.",
    "D202": "CPU and memory defaults are deployment settings used by step 70, not API responses.",
    "D206": "Routing-table consistency is a build test and contract-review item.",
    "D207": "CDM owner findings are documentation items and do not change the decided API behavior.",
    "D209": "UI only; the status confirmation dialog is added in step 60.",
    "D210": "UI only; the External vocabularies screen is added in step 60.",
}

lines = [
    "# Coverage",
    "",
    "## Scope and assumptions",
    "",
    "- The supplied OpenAPI contract has 13 paths and is binding subject to D39, D79 and later decisions. The input has no specified Gherkin files, seed data or regression register, so no specified or regression scenarios were copied.",
    "- The store is never reset. Scenario data uses a unique 12-character run id. The three-character boundary scenario retries a collision because a persistent store cannot guarantee a unique three-letter name.",
    "- `VOCABULARY_CONTENT_BASE_URL` supplies the content base used in references. `LONG_URL_SIZE` and `LONG_HEADER_SIZE` control the oversized-request tests because D158 and D178 give no numeric threshold.",
    "- The short-token scenario uses the 10-second client from E8. UI criteria are left for step 60. No component was started for this check.",
    "- D179 keeps SIMPL-18162/AC4 as `@wip`: no 500 fault injection is provided. Unit tests and the D44 503 scenarios are the decided coverage.",
    "",
    "## Findings",
    "",
    "- SIMPL-18184/AC2 says a deprecated reference blocks creation. D11 and D47 require a non-blocking warning; the UI scenarios follow the later decisions and show the warning.",
    "- D209 status dialogs do not reliably focus 'Cancel'. The focus stays on the modal Close button in the mouse and keyboard flows, contrary to the decided focus.",
    "- D72 and D114: the UI shows the decided 404 text after a failed status change but omits the problem detail from the alert.",
    "- D65 asks for IRIs in angle brackets in S1 to S5 locations. The S4 response and its validation report omit the angle brackets.",
    "- D81 is withdrawn by D82. D70's empty-part rejection is replaced by D121. D43's five-write example is limited to four by D119. These later decisions are applied.",
    "- D158 and D178 require 414 and 431 but do not state size thresholds. The suite makes those test sizes configurable rather than claiming a decided threshold.",
    "- D39 and D79 record the OpenAPI differences, with later changes in D91, D110 and D116. The suite follows those decisions. D41 also overrides the OpenAPI's internal-not-found refs on external GET and DELETE paths with ExternalVocabularyNotFoundResponse.",
    "",
    "## Acceptance criteria",
    "",
    "| Criterion | Scenarios or reason |",
    "|---|---|",
]

for story in ids["stories"]:
    for ac in story["acs"]:
        if ac["struck"]:
            continue
        tag = "AC_" + ac["id"].replace("/AC", "_AC")
        refs = references(tag)
        if refs:
            suffix = ""
            if "wip" in tag_scenarios and any(tag in scenario["tags"] and "wip" in scenario["tags"] for feature in features for scenario in feature["elements"]):
                suffix = " (`@wip`, D179)"
            lines.append(f"| {ac['id']} | {refs}{suffix} |")
        elif ac["id"] == "SIMPL-18184/AC2":
            lines.append(f"| {ac['id']} | UI only, step 60. D11 and D47 contradict its blocking text and require a warning; see Findings. |")
        else:
            lines.append(f"| {ac['id']} | UI only; browser steps are added in step 60. |")

lines.extend([
    "",
    "## Decisions",
    "",
    "| Decision | Scenarios, load task or reason |",
    "|---|---|",
])

for decision in decisions:
    decision_id = decision["id"]
    refs = references(decision_id)
    manual = load_coverage.get(decision_id)
    if refs and manual:
        content = refs + "<br>" + manual
    elif refs:
        content = refs
    elif manual:
        content = manual
    else:
        content = reasons.get(decision_id)
        if not content:
            raise RuntimeError(f"No scenario or reason for {decision_id}")
    lines.append(f"| {decision_id} | {content} |")

lines.extend([
    "",
    "## Quality targets",
    "",
    "| Target | Verification or reason |",
    "|---|---|",
])

for decision in decisions:
    decision_id = decision["id"]
    if not re.fullmatch(r"Q\d+", decision_id):
        continue
    refs = references(decision_id)
    manual = load_coverage.get(decision_id)
    content = "<br>".join(item for item in (refs, manual) if item) or reasons[decision_id]
    lines.append(f"| {decision_id} | {content} |")

lines.extend([
    "",
    "NFR-13: Q1, Q2 and Q4 have API or load verification. Q3 and Q5 need operational or build measurements in step 70. Q6 belongs to step 60. Q3 availability is not measured under D191.",
    "",
    "## Expanded scenario counts",
    "",
    "| Feature | Scenarios |",
    "|---|---:|",
])

for name, count in sorted(feature_counts.items()):
    lines.append(f"| {name} | {count} |")

rule_ids = {rule["id"] for rule in rules}
kind_tests = {
    "criterion": lambda tag: tag.startswith("AC_"),
    "decision": lambda tag: bool(re.fullmatch(r"[DE]\d+", tag)),
    "quality": lambda tag: bool(re.fullmatch(r"Q\d+", tag)),
    "rule": lambda tag: tag in rule_ids,
    "negative": lambda tag: tag == "negative",
    "ui": lambda tag: tag == "ui",
    "wip": lambda tag: tag == "wip",
    "store-down": lambda tag: tag == "store-down",
    "regression": lambda tag: tag == "regression" or bool(re.fullmatch(r"REG-\d+", tag)),
}
inventory = {"features": feature_counts, "total_scenarios": sum(feature_counts.values()), "tag_kinds": {}}
for kind, matches in kind_tests.items():
    identities = set()
    for tag, scenarios in tag_scenarios.items():
        if matches(tag):
            identities.update(scenarios)
    inventory["tag_kinds"][kind] = len(identities)

lines.extend([
    "",
    "## Scenario counts by tag kind",
    "",
    "A scenario with several tags is counted once in each applicable kind.",
    "",
    "| Tag kind | Scenarios |",
    "|---|---:|",
])
for kind, count in inventory["tag_kinds"].items():
    lines.append(f"| {kind} | {count} |")

(ROOT / "COVERAGE.md").write_text("\n".join(lines) + "\n")
(ROOT / "reports" / "inventory.json").write_text(json.dumps(inventory, indent=2, sort_keys=True) + "\n")
print(json.dumps(inventory, indent=2, sort_keys=True))
