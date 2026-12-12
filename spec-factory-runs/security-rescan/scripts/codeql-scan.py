#!/usr/bin/env python3
"""CodeQL taint analysis of a build (judge side; the writer never sees it). Nothing is uploaded.
Java backend (build mode none: no compile needed) and the TypeScript/JavaScript UI, with the
security-extended query suites. Works on a scratch copy; the build folder is not touched.
Results: RUN/security/codeql-{java,js}.sarif and a "codeql" section in RUN/judge-security.json.
Usage: codeql-scan.py RUN [RUN...]"""
import json, shutil, subprocess, sys, collections, tempfile
from pathlib import Path

RUNS = Path.home() / "src/spec-factory-runs"
CQL = str(Path.home() / ".cache/sec-tools/codeql/codeql")
SKIP = {"node_modules", "repository", "target", ".venv", "dist", "acceptance", "coverage"}
LANGS = {"java": ("java", "codeql/java-queries:codeql-suites/java-security-extended.qls"),
         "js": ("javascript-typescript", "codeql/javascript-queries:codeql-suites/javascript-security-extended.qls")}


def sarif_summary(f):
    d = json.loads(f.read_text())
    rules, items = {}, []
    for run in d.get("runs", []):
        for r in run["tool"]["driver"].get("rules", []):
            p = r.get("properties", {})
            rules[r["id"]] = (p.get("security-severity"), p.get("problem.severity") or r.get("defaultConfiguration", {}).get("level"))
        for x in run.get("results", []):
            sev, prob = rules.get(x["ruleId"], (None, None))
            loc = x["locations"][0]["physicalLocation"]
            items.append([x["ruleId"], float(sev) if sev else None, loc["artifactLocation"]["uri"], loc.get("region", {}).get("startLine")])
    band = lambda s: "critical" if s and s >= 9 else "high" if s and s >= 7 else "medium" if s and s >= 4 else "low" if s else "quality"
    return {"by_severity": dict(collections.Counter(band(i[1]) for i in items)),
            "by_rule": collections.Counter(i[0] for i in items).most_common(), "items": items}


def scan(run):
    R = RUNS / f"simpl-open-vocabulary-manager-{run}"
    W = R / "build/work"
    out = R / "security"; out.mkdir(exist_ok=True)
    res = {}
    with tempfile.TemporaryDirectory(dir="/tmp/claude-0") as t:
        src = Path(t) / "src"
        shutil.copytree(W, src, ignore=lambda d, names: [n for n in names if n in SKIP])
        for key, (lang, suite) in LANGS.items():
            db = Path(t) / f"db-{key}"
            p = subprocess.run([CQL, "database", "create", str(db), f"--language={lang}", "--build-mode=none",
                                f"--source-root={src}", "--overwrite", "--threads=0"], capture_output=True, text=True, timeout=3600)
            if p.returncode:
                res[key] = {"error": (p.stdout + p.stderr)[-1500:]}; continue
            sf = out / f"codeql-{key}.sarif"
            p = subprocess.run([CQL, "database", "analyze", str(db), suite, "--format=sarif-latest", f"--output={sf}",
                                "--threads=0", "--ram=4000"], capture_output=True, text=True, timeout=5400)
            res[key] = sarif_summary(sf) if sf.exists() else {"error": (p.stdout + p.stderr)[-1500:]}
            shutil.rmtree(db, ignore_errors=True)
    f = R / "judge-security.json"
    d = json.loads(f.read_text()) if f.exists() else {"run": run}
    d["codeql"] = res
    f.write_text(json.dumps(d, indent=1))
    print(run, {k: v.get("by_severity", "ERROR " + v.get("error", "")[-200:]) for k, v in res.items()}, flush=True)


if __name__ == "__main__":
    for run in sys.argv[1:]:
        scan(run)
