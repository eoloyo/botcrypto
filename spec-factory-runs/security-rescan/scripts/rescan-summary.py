#!/usr/bin/env python3
"""results/*.json -> results/SUMMARY.md (one row per build). Usage: rescan-summary.py"""
import json, sys, time
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parent))
from rescan_common import RESULTS, runs

RULE_WORDS = {
    "java/polynomial-redos": "regex with polynomial backtracking on user input (ReDoS)",
    "java/regex-injection": "user input used as a regular expression",
    "java/log-injection": "user input written to logs unescaped",
    "java/ssrf": "server-side request forgery",
    "java/sparql-injection": "SPARQL injection",
    "java/path-injection": "path traversal",
    "java/xxe": "XML external entity",
    "java/spring-disabled-csrf-protection": "CSRF protection disabled",
    "java/error-message-exposure": "error details / stack trace sent to the client",
    "java/stack-trace-exposure": "stack trace sent to the client",
    "java/information-exposure-through-error-message": "error message exposed to the client",
    "java/insecure-cookie": "cookie without Secure flag",
    "java/unsafe-deserialization": "unsafe deserialization",
    "java/uncontrolled-allocation-size": "user-controlled allocation size",
    "js/xss": "cross-site scripting",
    "js/xss-through-dom": "DOM-based cross-site scripting",
    "js/client-side-unvalidated-url-redirection": "open redirect in the UI",
    "js/incomplete-sanitization": "incomplete string sanitisation",
    "js/missing-token-validation": "missing CSRF token validation",
    "js/insecure-randomness": "insecure randomness",
    "js/clear-text-storage-of-sensitive-data": "sensitive data stored in clear text",
    "js/polynomial-redos": "regex with polynomial backtracking (ReDoS)",
    "js/user-controlled-bypass": "security check bypassable by user-controlled value",
    "java/tainted-arithmetic": "user-controlled arithmetic that can overflow",
    "java/comparison-with-wider-type": "loop counter compared with a wider type (possible infinite loop)",
}


def n(d, *ks):
    for k in ks:
        if not isinstance(d, dict):
            return 0
        d = d.get(k, {})
    return d if isinstance(d, int) else 0


def zap_cell(z):
    if not isinstance(z, dict) or "alerts_by_risk" not in z:
        return "not run" if z.get("skipped") or z.get("error") else "—"
    a = z["alerts_by_risk"]
    return f"{a.get('High', 0)} / {a.get('Medium', 0)}"


def findings(d):
    out = list(d.get("notes", []))
    c = d.get("codeql", {})
    seen = set()
    for lang in ("java", "js"):
        for r in c.get(lang, {}).get("by_rule", []):
            if r["band"] in ("critical", "high", "medium") and r["rule"] not in seen:
                seen.add(r["rule"])
                ex = next((i for i in c[lang]["items"] if i["rule"] == r["rule"]), None)
                where = f" (`{Path(ex['file']).name}:{ex['line']}`)" if ex else ""
                out.append(f"CodeQL {r['band']}: {RULE_WORDS.get(r['rule'], r['rule'])} ×{r['count']}{where}")
    s = d.get("schemathesis", {})
    if s.get("server_errors") and not any(x.startswith("5xx") for x in out):
        ops = sorted({f["operation"] for f in s.get("failures", []) if "Server error" in f["check"]})
        out.append(f"API returns 5xx on fuzzed input ({', '.join(ops[:3])}{'…' if len(ops) > 3 else ''})")
    for key, label in (("zap_api", "ZAP API"), ("zap_ui", "ZAP UI")):
        for a in d.get(key, {}).get("alerts", []) if isinstance(d.get(key), dict) else []:
            if a["risk"] in ("High", "Medium") and not any(a["name"].split()[0] in x and label.split()[0] in x for x in out if "ZAP High" in x):
                out.append(f"{label} {a['risk']}: {a['name']}")
    st = d.get("stack", {})
    if st and not st.get("started", True) and not any(x.startswith("stack did not start") for x in out):
        out.insert(0, f"stack did not start: {st.get('reason', '')}")
    return out


def main():
    rows = []
    for run in runs():
        f = RESULTS / f"{run}.json"
        if not f.exists():
            continue
        d = json.loads(f.read_text())
        cq = d.get("codeql", {}).get("total_by_severity", {})
        s = d.get("schemathesis", {})
        st = "—" if "server_errors" not in s else f"{s['server_errors']} / {s.get('unique_failures', 0)}"
        if s.get("skipped") or s.get("error"):
            st = "not run"
        f_ = findings(d)
        rows.append(f"| {run} | {cq.get('critical', 0)} | {cq.get('high', 0)} | {cq.get('medium', 0)} | {st} | "
                    f"{zap_cell(d.get('zap_api'))} | {zap_cell(d.get('zap_ui'))} | {'; '.join(f_) or 'nothing at medium or above'} |")
    md = [
        "# Security rescan: summary",
        "",
        f"Generated {time.strftime('%Y-%m-%d %H:%M UTC', time.gmtime())} by `scripts/rescan-summary.py` from `results/<run>.json`.",
        "",
        "Columns: CodeQL alerts by security severity (critical >= 9.0, high >= 7.0, medium >= 4.0; java + javascript-typescript,",
        "security-extended suites, build mode none). Schemathesis: operations answering 5xx / unique failures of all checks.",
        "ZAP: High / Medium alerts (alert types, not instances). `not run`: the stack did not start or the target did not",
        "answer (see the last column and `errors`/`notes` in the build's JSON).",
        "",
        "| Build | CQ crit | CQ high | CQ med | Schemathesis 5xx / failures | ZAP API H / M | ZAP UI H / M | Most important findings |",
        "|---|---|---|---|---|---|---|---|",
        *rows,
        "",
    ]
    outcomes = []
    for run in runs():
        f = RESULTS / f"{run}.json"
        if f.exists():
            d = json.loads(f.read_text())
            st = d.get("stack", {})
            state = "started" if st.get("started") else "did not start"
            sn = d.get("stack_notes", [])
            if sn or not st.get("started"):
                outcomes.append(f"- **{run}** ({state}): " + "; ".join(sn or [st.get("reason", "")]))
    md += ["## Stack outcomes and adaptations", "",
           "Builds not listed started with their own `stack.sh up` without changes (Fuseki binaries and `fuseki/dist`",
           "restored where needed, see below).", "", *outcomes, ""]
    extra = RESULTS / "SUMMARY-notes.md"
    if extra.exists():
        md += [extra.read_text()]
    (RESULTS / "SUMMARY.md").write_text("\n".join(md))
    print("\n".join(md))


if __name__ == "__main__":
    main()
