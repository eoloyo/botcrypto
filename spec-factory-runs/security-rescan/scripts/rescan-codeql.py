#!/usr/bin/env python3
"""CodeQL (build mode none) on java and javascript-typescript, security-extended suites, for each build.
Adapted from codeql-scan.py. Usage: rescan-codeql.py [RUN ...]  (default: all builds)"""
import collections, json, shutil, subprocess, sys, tempfile
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parent))
from rescan_common import runs, work, load, save, keep_raw

CQL = "/root/scan/tools/codeql/codeql"
SKIP = {"node_modules", "repository", "target", ".venv", "dist", "acceptance", "coverage", ".angular",
        "fuseki-download", "downloads", "extracted", ".m2"}
LANGS = {"java": ("java", "codeql/java-queries:codeql-suites/java-security-extended.qls"),
         "js": ("javascript-typescript", "codeql/javascript-queries:codeql-suites/javascript-security-extended.qls")}


def band(s):
    return "critical" if s is not None and s >= 9 else "high" if s is not None and s >= 7 else \
        "medium" if s is not None and s >= 4 else "low" if s is not None else "no-score"


def sarif_summary(f):
    d = json.loads(Path(f).read_text())
    rules, items = {}, []
    for run in d.get("runs", []):
        drv = run["tool"]["driver"]
        allrules = list(drv.get("rules", []))
        for ext in run["tool"].get("extensions", []):
            allrules += ext.get("rules", [])
        for r in allrules:
            p = r.get("properties", {})
            rules[r["id"]] = (p.get("security-severity"), r.get("shortDescription", {}).get("text", ""))
        for x in run.get("results", []):
            sev, desc = rules.get(x["ruleId"], (None, ""))
            loc = x["locations"][0]["physicalLocation"]
            items.append({"rule": x["ruleId"], "severity": float(sev) if sev else None, "band": band(float(sev) if sev else None),
                          "file": loc["artifactLocation"]["uri"], "line": loc.get("region", {}).get("startLine"),
                          "message": x.get("message", {}).get("text", "")[:300], "title": desc})
    items.sort(key=lambda i: -(i["severity"] or 0))
    by_rule = collections.Counter((i["rule"], i["band"], i["severity"]) for i in items)
    return {"by_severity": dict(collections.Counter(i["band"] for i in items)),
            "by_rule": [{"rule": r, "band": b, "severity": s, "count": n} for (r, b, s), n in by_rule.most_common()],
            "items": items}


def scan(run):
    W = work(run)
    res = {"tool": subprocess.run([CQL, "version", "--format=terse"], capture_output=True, text=True).stdout.strip()}
    with tempfile.TemporaryDirectory(dir="/root/scan") as t:
        src = Path(t) / "src"
        shutil.copytree(W, src, ignore=lambda d, names: [n for n in names if n in SKIP], symlinks=True)
        for key, (lang, suite) in LANGS.items():
            db = Path(t) / f"db-{key}"
            p = subprocess.run([CQL, "database", "create", str(db), f"--language={lang}", "--build-mode=none",
                                f"--source-root={src}", "--overwrite", "--threads=0"], capture_output=True, text=True, timeout=3600)
            if p.returncode:
                out = p.stdout + p.stderr
                if "no source code" in out.lower() or "did not detect any code" in out.lower() or "no javascript or typescript code" in out.lower():
                    res[key] = {"skipped": "no source code for this language", "detail": out[-400:]}
                else:
                    res[key] = {"error": out[-1500:]}
                continue
            sf = Path(t) / f"codeql-{key}.sarif"
            p = subprocess.run([CQL, "database", "analyze", str(db), suite, "--format=sarif-latest", f"--output={sf}",
                                "--threads=0", "--ram=8000"], capture_output=True, text=True, timeout=5400)
            if sf.exists():
                res[key] = sarif_summary(sf)
                res[key]["raw_kept"] = keep_raw(run, sf, f"codeql-{key}.sarif")
            else:
                res[key] = {"error": (p.stdout + p.stderr)[-1500:]}
            shutil.rmtree(db, ignore_errors=True)
    tot = collections.Counter()
    for k in LANGS:
        tot.update(res.get(k, {}).get("by_severity", {}))
    res["total_by_severity"] = dict(tot)
    d = load(run)
    d["codeql"] = res
    d["errors"] = [e for e in d["errors"] if not e.startswith("codeql")] + \
        [f"codeql {k}: {res[k]['error'][-300:]}" for k in LANGS if "error" in res.get(k, {})]
    save(run, d)
    print(run, {k: res[k].get("by_severity", res[k].get("skipped") or "ERROR") for k in LANGS}, flush=True)


if __name__ == "__main__":
    for r in sys.argv[1:] or runs():
        try:
            scan(r)
        except Exception as e:
            d = load(r); d["errors"].append(f"codeql: {e}"); save(r, d); print(r, "EXC", e, flush=True)
