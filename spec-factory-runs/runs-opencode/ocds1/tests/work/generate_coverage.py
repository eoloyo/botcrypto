import json
from collections import defaultdict
from pathlib import Path

from behave.parser import parse_file

WORK = Path(__file__).resolve().parent
ROOT = WORK.parent
FEATURES = WORK / "features"

SUPPLEMENTAL = {
    "Q1": "Load: `load/seed.py` and `load/locustfile.py`; run `./run.sh load`. Results are written to `reports/load.json`.",
    "Q3": "Operational: availability needs production monitoring (D191). The backup and restore round trip is a build operations check, not an HTTP scenario.",
    "Q4": "Load: 19 reading Governance Authority users, one writing Governance Authority user, 10 consuming search users, and a 1000 by 20 seed. Two backend instances are a deployment finish-line check.",
    "Q5": "Build verification: JaCoCo, Trivy, and bounded store-query tests belong to the component build, not this black-box HTTP suite.",
    "D71": "Load: the separate five-MB mode measures two creates and two new versions against the 30 s target.",
    "D99": "Load: `load/seed.py` defaults to 1000 vocabularies, 20 versions, and 10 KB files. One dispatched task per user class offers 20 reads/s and 1 write/s for five minutes after warm-up.",
    "D136": "Load: `load/locustfile.py` reports p50, p95, p99, errors, and verdicts separately for every read and write operation.",
    "D183": "Load: `WriteUser` offers one write/s with no retry or client-side upload-slot control. HTTP failures count as errors.",
    "D188": "Load: the suite never resets the store. The D99 seed is added to data already present, and all seeded reads use unique names.",
}

REASONS = {
    "D2": "Input pinned to the supplied CDM snapshot. This is a source-control decision, not runtime behaviour.",
    "D61": "SIMPL-28680 and its six criteria are outside the live inventory. There is no live behaviour to test.",
    "D79": "Umbrella contract-change decision. Each observable change is tested under its own decision, including D5, D7, D10, D17, D19, D21, D22, D27, D37, D38, D49, D52, D56, D63, D67, D70, D73, D76, and D169.",
    "D80": "Log content is not exposed through the public HTTP API and logs are outside this HTTP-only suite.",
    "D81": "Superseded by D82 and D102. The current requirement is two or more instances, checked at deployment rather than by a single-instance API scenario.",
    "E6": "Product, licence, and reuse choices are verified by build inputs and REUSE.md, not by HTTP scenarios.",
    "D83": "Store users, passwords, admin endpoints, and network isolation are deployment configuration. The store publishes no host port for this suite.",
    "D85": "SPARQL query shape and query counts require store access or component unit tests. Public paging outcomes are covered under D22, D25, D35, and D41.",
    "D87": "Logical and physical models plus openapi-decided.yaml are documentation deliverables, not runtime scenarios.",
    "D88": "Realm-key cooldown needs control of Keycloak keys and fetch timing. D44 assigns identity-provider fault cases to component unit tests.",
    "D89": "Backup scheduling, restore ordering, and backend shutdown are operational recovery checks under Q3.",
    "D93": "Validator selection and contract comparison are component build tests and REUSE.md deliverables. Decided request outcomes have API scenarios.",
    "D94": "Library choices are build and reuse decisions. Their externally visible token, tracing, and store outcomes are covered separately.",
    "D95": "Spotless, ESLint, Prettier, and UI component tests run in the component build, not in this Python HTTP suite.",
    "D96": "JSON log fields and MDC values require log access, which the black-box HTTP profile does not provide.",
    "D97": "CDM inputs, EUPL licence text, and glossary files are documentation deliverables.",
    "D98": "Loopback binding, management-network isolation, and container resource variables are deployment configuration.",
    "D102": "Two replicas behind the proxy are a stack finish-line and smoke-test requirement, not something a client scenario can prove.",
    "D103": "Circuit-breaker state needs a controllable failing store and metrics access. Only the fixed unreachable-store profile is supplied.",
    "D104": "The exception class and handler structure are internal. All decided public problem outcomes are tested under D48.",
    "D105": "LogWrapper and log shipping are excluded library and platform concerns. JSON logging is not observable through the API.",
    "D106": "The physical location of file bytes is internal. Exact stored-byte downloads are tested under D29 and D70.",
    "D107": "Absence of a host store port is a deployment property, not an API response.",
    "D108": "Lazy realm-key fetching and its health transition need identity-provider fault control assigned to component unit tests by D44.",
    "D117": "CDM findings and logical-model naming are documentation work for the CDM owner and build.",
    "D120": "Management-port networking and proxy routing are stack configuration checked by smoke.sh, not public vocabulary API behaviour.",
    "D124": "The external base IRI affects internal resolution only; no distinct public response is decided for the supplied validation cases.",
    "D129": "Unknown-key behaviour after a failed fetch needs Keycloak fault injection assigned to component unit tests by D44.",
    "D131": "The start command and local secret creation belong to stack.sh and the clean-start finish line.",
    "D134": "Breaker failure classification needs store fault injection and metrics. Public health behaviour with an unreachable store is covered under D44.",
    "D135": "Avoiding single-implementation interfaces is a source-style decision recorded as a build deviation.",
    "D152": "The container liveness probe is on the internal management port. Public GET /v1/health readiness is covered under D44.",
    "D156": "Fuseki compaction and its schedule are operational scripts, not public API behaviour.",
    "D157": "Conditional-write backoff and jitter need a controllable store call journal and timing control not present in the profile.",
    "D164": "Failed-token limiting belongs to the Tier 1 gateway and is explicitly outside the local component.",
    "D165": "createdBy API output is tested under D27. Personal-data documentation, log exclusion, and encryption are build or platform checks.",
    "D167": "PrimeVue and Tailwind are UI build choices. Browser behaviour is covered by the Playwright UI scenarios.",
    "D173": "Store and proxy logs are not exposed by the HTTP profile and are outside this suite.",
    "D174": "Parallel first-key-fetch coordination needs identity-provider fault injection assigned to component unit tests by D44.",
    "D175": "Third-party image patching and scan exceptions belong to Trivy and SECURITY-SCAN.md.",
    "D176": "Status-change receipts have no public API and their one-hour cleanup is an internal store job.",
    "D185": "TLS, encryption, token limiting, and alerting are explicit platform responsibilities recorded as deviations.",
    "D186": "THREATS.md and the platform alert path are documentation and operations deliverables.",
    "D187": "Recording provisional MUST-rule deviations is a documentation obligation, not runtime behaviour.",
    "D189": "This replaces Q4 wording. The resulting load and two-instance checks are recorded under Q4 and D102.",
    "D190": "Management-port exposure and proxy /actuator rejection are stack smoke-test checks.",
    "D191": "Availability is explicitly not measured in a factory build. Recovery remains an operational Q3 check.",
    "D193": "Fuseki compaction authorization is an internal-network deployment risk accepted by decision, not an API scenario.",
    "D194": "SHA-256 is an implementation choice. Identical-version public behaviour is tested under D46.",
    "D201": "Store 401 and 403 responses need store fault injection not supplied by the profile. Client 500 mapping is assigned to component tests.",
    "D202": "CPU and memory values are deployment defaults. Q1 and D92 must be run with those values; they are not HTTP scenarios.",
    "D206": "A single routing table is an internal consistency requirement. Public status-code ordering is tested under D63, D67, and D139.",
    "D207": "CDM differences and owner questions are documentation deliverables; D10 warning behaviour remains tested.",
}

NOTES = {
    "D27": "The missing-email fallback is WIP because the profile has no such user.",
    "D44": "Unreachable-store cases are live. Slow-store retries are WIP; identity-provider faults are assigned to unit tests.",
    "D86": "The API correlation-id behaviour is covered. Log forwarding and metrics are build or operations checks.",
    "D179": "Fault injection is assigned to unit tests; the API scenario is WIP.",
    "D132": "Issuer, audience, and expiry cases are live. The future not-before case is WIP because the profile cannot mint that token.",
    "Q6": "Axe WCAG 2.1 AA and keyboard checks run on the list, details, internal forms, and external pages. Results are written to reports/ui-accessibility.json.",
}


def collect():
    by_tag = defaultdict(list)
    feature_rows = []
    for path in sorted(FEATURES.rglob("*.feature")):
        feature = parse_file(str(path))
        rows = []
        for scenario in feature.scenarios:
            expanded = getattr(scenario, "scenarios", None) or [scenario]
            tags = {str(tag) for tag in scenario.tags}
            row = {
                "file": path.relative_to(WORK).as_posix(),
                "feature": feature.name,
                "name": scenario.name,
                "tags": tags,
                "count": len(expanded),
                "steps": sum(len(item.steps) for item in expanded),
            }
            rows.append(row)
            for tag in tags:
                by_tag[tag].append(row)
        feature_rows.append((path.relative_to(WORK).as_posix(), feature.name, rows))
    return by_tag, feature_rows


def labels(rows):
    result = []
    if any("ui" not in row["tags"] and "store_down" not in row["tags"] and "wip" not in row["tags"] for row in rows):
        result.append("API")
    if any("store_down" in row["tags"] and "wip" not in row["tags"] for row in rows):
        result.append("store-down")
    if any("wip" in row["tags"] and "ui" not in row["tags"] and "store_down" not in row["tags"] for row in rows):
        result.append("API WIP")
    if any("wip" in row["tags"] and "store_down" in row["tags"] for row in rows):
        result.append("store-down WIP")
    if any("ui" in row["tags"] and "wip" in row["tags"] for row in rows):
        result.append("UI WIP")
    if any("ui" in row["tags"] and "manual" in row["tags"] for row in rows):
        result.append("UI manual")
    if any("ui" in row["tags"] and "wip" not in row["tags"] and "manual" not in row["tags"] for row in rows):
        result.append("UI")
    return result


def clean(text):
    return text.replace("|", "\\|").replace("\n", " ")


def scenario_evidence(rows):
    values = []
    for row in rows:
        suffix = " (" + str(row["count"]) + " cases)" if row["count"] > 1 else ""
        values.append("`" + row["file"] + "`: " + clean(row["name"]) + suffix)
    return "<br>".join(values)


def wip_reason(row):
    if "ui" in row["tags"]:
        return "Browser steps, axe, and keyboard execution are deferred to step 60."
    if "D179" in row["tags"]:
        return "D179 assigns fault injection to unit tests; no API fault endpoint exists."
    if "D27" in row["tags"]:
        return "The build profile has no test user whose token lacks an email claim."
    if "D44" in row["tags"]:
        return "Requires STORE_SLOW_API_URL, a store delayed by more than 10 s, and a call journal for retry verification."
    if "D132" in row["tags"]:
        return "Requires TOKEN_CLIENT_FUTURE or a token minting endpoint that can set a future not-before claim."
    return "The required environment-controlled fault is not present in the build profile."


def main():
    by_tag, feature_rows = collect()
    ids = json.loads((ROOT / "input/ids.json").read_text())
    decisions = json.loads((ROOT / "input/decisions/decisions.json").read_text())
    criteria = [
        (story["key"], story["title"], criterion["id"])
        for story in ids["stories"]
        for criterion in story.get("acs", [])
        if not criterion.get("struck", False)
    ]
    assert len(criteria) == 85
    assert len(decisions) == 224
    missing_criteria = [criterion for _, _, criterion in criteria if "AC_" + criterion.replace("/", "_") not in by_tag]
    assert not missing_criteria, "Uncovered criteria: " + ", ".join(missing_criteria)
    decision_ids = {decision["id"] for decision in decisions}
    unknown = sorted(
        tag for tag in by_tag
        if (tag.startswith("D") or tag.startswith("E") or tag.startswith("Q"))
        and tag[1:].isdigit()
        and tag not in decision_ids
    )
    assert not unknown, "Unknown decision tags: " + ", ".join(unknown)
    uncovered = [
        decision["id"] for decision in decisions
        if decision["id"] not in by_tag
        and decision["id"] not in SUPPLEMENTAL
        and decision["id"] not in REASONS
    ]
    assert not uncovered, "Decisions without evidence or reason: " + ", ".join(uncovered)

    all_rows = [row for _, _, rows in feature_rows for row in rows]
    scenario_count = sum(row["count"] for row in all_rows)
    step_count = sum(row["steps"] for row in all_rows)
    lines = [
        "# Coverage",
        "",
        "Generated from the Gherkin tags and the frozen input inventories. Run `.venv/bin/python generate_coverage.py` after changing features or decisions.",
        "",
        "The current suite contains " + str(scenario_count) + " expanded scenarios and " + str(step_count) + " expanded steps. API and store-down labels exclude WIP. UI scenarios use Playwright. Scenario results are in reports/ui.json. Axe writes reports/ui-accessibility.json when a page can be reached.",
        "",
        "## Scenario counts",
        "",
        "| Feature | Live API | Live store-down | UI | Other WIP | Total |",
        "|---|---:|---:|---:|---:|---:|",
    ]
    totals = [0, 0, 0, 0, 0]
    for path, name, rows in feature_rows:
        api = sum(row["count"] for row in rows if "ui" not in row["tags"] and "store_down" not in row["tags"] and "wip" not in row["tags"])
        store = sum(row["count"] for row in rows if "store_down" in row["tags"] and "wip" not in row["tags"])
        ui = sum(row["count"] for row in rows if "ui" in row["tags"] and "wip" not in row["tags"])
        wip = sum(row["count"] for row in rows if "wip" in row["tags"] and "ui" not in row["tags"])
        total = sum(row["count"] for row in rows)
        values = [api, store, ui, wip, total]
        totals = [a + b for a, b in zip(totals, values)]
        lines.append("| `" + path + "` | " + " | ".join(str(value) for value in values) + " |")
    lines.extend([
        "| **Total** | " + " | ".join("**" + str(value) + "**" for value in totals) + " |",
        "",
        "## Live acceptance criteria",
        "",
        "| Criterion | Story | Coverage | Scenario evidence |",
        "|---|---|---|---|",
    ])
    for story_key, title, criterion in criteria:
        rows = by_tag["AC_" + criterion.replace("/", "_")]
        lines.append("| " + criterion + " | " + clean(story_key + ": " + title) + " | " + ", ".join(labels(rows)) + " | " + scenario_evidence(rows) + " |")

    lines.extend([
        "",
        "## Decisions and quality questions",
        "",
        "Every entry has scenario evidence, separate load or build evidence, or a reason why this HTTP suite does not test it.",
        "",
        "| ID | Topic | Coverage | Evidence or reason not tested |",
        "|---|---|---|---|",
    ])
    for decision in decisions:
        identifier = decision["id"]
        rows = by_tag.get(identifier, [])
        coverage = labels(rows)
        evidence = []
        if rows:
            evidence.append(scenario_evidence(rows))
        if identifier in SUPPLEMENTAL:
            supplemental = SUPPLEMENTAL[identifier]
            coverage.append(supplemental.split(":", 1)[0])
            evidence.append(supplemental)
        if identifier in NOTES:
            evidence.append(NOTES[identifier])
        if not rows and identifier not in SUPPLEMENTAL:
            coverage.append("Not an HTTP scenario")
            evidence.append(REASONS[identifier])
        lines.append("| " + identifier + " | " + clean(decision["topic"]) + " | " + ", ".join(dict.fromkeys(coverage)) + " | " + "<br>".join(evidence) + " |")

    lines.extend([
        "",
        "## WIP and missing environment settings",
        "",
        "| Scenario | Reason |",
        "|---|---|",
    ])
    for row in all_rows:
        if "wip" in row["tags"]:
            lines.append("| `" + row["file"] + "`: " + clean(row["name"]) + " | " + wip_reason(row) + " |")
    lines.extend([
        "",
        "Missing settings are `STORE_SLOW_API_URL` with a controllable delay and call journal, `TOKEN_CLIENT_FUTURE` or an equivalent token minting endpoint, and a test user whose token has no email claim. The 500 fault-injection case belongs to unit tests under D179.",
        "",
        "## Assumptions and specification findings",
        "",
        "- `CONTENT_BASE_URL` must equal the stack's public content base. The default is `https://authority.example/vocabulary-manager`.",
        "- The store is never reset. Tests use unique names and filtered reads; external-list checks use their own baseline rather than assuming a global count or order.",
        "- No specified Gherkin, regression register, neighbour reference implementation, or preloaded seed data was supplied.",
        "- SIMPL-18184/AC2 says blocking, but D11 and D47 require a warning with HTTP 201. The tests follow the decisions.",
        "- SIMPL-18184/AC4 wording differs from D14 and D72 on when and where the UI warning appears. The UI scenario follows the later decisions.",
        "- SIMPL-18180 browser wording is refined by D9, D13, D60, D62, and D76: browser syntax checking is immediate, semantic checking occurs on submit, and field errors do not disable Submit.",
        "- D60's earlier no-confirmation status text is refined by D209, which requires confirmation. D43's five-writer wording is refined by D119 to four. D70's empty-part wording is refined by D121.",
        "- D81's withdrawn single-instance wording is replaced by D82, D102, and D189. D81 itself remains documented as superseded.",
        "- UI login uses Keycloak's standard text, password, and submit control types. No login labels or callback route are decided, so the tests do not depend on build-specific login names or test ids.",
        "- UI selectors use decided routes, labels, roles, accessible names, table headers, and messages. API fault injection stubs only the next API request and returns a problem json response.",
        "- No UI scenario is manual. All 62 expanded UI scenarios have browser steps.",
        "",
    ])
    output = WORK / "COVERAGE.md"
    output.write_text("\n".join(lines))
    print("Wrote " + str(output))
    print("Criteria: " + str(len(criteria)) + "; decisions: " + str(len(decisions)) + "; scenarios: " + str(scenario_count) + "; steps: " + str(step_count))


if __name__ == "__main__":
    main()
