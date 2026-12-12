#!/usr/bin/env python3
"""Independent security scan of a build (judge side; the writer never sees it).
Trivy (native binary): dependencies (HIGH/CRITICAL CVEs), secrets, Dockerfile/config misconfigurations (HIGH/CRITICAL).
Semgrep (public registry rules): OWASP Top 10, security audit, secrets, Java, TypeScript/JavaScript, Dockerfile.
Optionally Trivy on the stack's images (--images), when they are built.
Usage: sec-scan.py RUN [RUN...] [--images]   ->  RUN/judge-security.json (+ RUN/security/ raw reports)"""
import json, os, subprocess, sys, collections, datetime
from pathlib import Path

RUNS = Path.home() / "src/spec-factory-runs"
TRIVY = str(Path.home() / ".cache/sec-tools/trivy")
CACHE = str(Path.home() / ".cache/sec-tools/cache")
SEMGREP = str(Path.home() / ".cache/sec-venv/bin/semgrep")
ENV = dict(os.environ, SSL_CERT_FILE="/root/.ccr/ca-bundle.crt")
SKIP = ["node_modules", "repository", "target", ".venv", "dist", "acceptance", ".m2", "build"]
RULES = ["p/owasp-top-ten", "p/security-audit", "p/secrets", "p/java", "p/typescript", "p/javascript", "p/dockerfile"]


def sh(cmd, **kw):
    return subprocess.run(cmd, env=ENV, capture_output=True, text=True, **kw)


def trivy_counts(path):
    d = json.loads(Path(path).read_text())
    out = {"vuln": collections.Counter(), "secret": collections.Counter(), "misconfig": collections.Counter(), "items": []}
    for r in d.get("Results") or []:
        for v in r.get("Vulnerabilities") or []:
            out["vuln"][v["Severity"]] += 1
            out["items"].append(["vuln", v["Severity"], r["Target"], v["VulnerabilityID"], v.get("PkgName"), v.get("FixedVersion") or ""])
        for s in r.get("Secrets") or []:
            out["secret"][s["Severity"]] += 1
            out["items"].append(["secret", s["Severity"], r["Target"], s["RuleID"], s.get("StartLine"), ""])
        for m in r.get("Misconfigurations") or []:
            if m.get("Status") == "FAIL":
                out["misconfig"][m["Severity"]] += 1
                out["items"].append(["misconfig", m["Severity"], r["Target"], m["ID"], m.get("Title"), ""])
    return out


def scan(run, images=False):
    R = RUNS / f"simpl-open-vocabulary-manager-{run}"
    W = R / "build/work"
    out = R / "security"
    out.mkdir(exist_ok=True)
    res = {"run": run, "time": datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%d %H:%M UTC"),
           "tools": {"trivy": sh([TRIVY, "--version"]).stdout.split("\n")[0], "semgrep": sh([SEMGREP, "--version"]).stdout.strip()}}
    # Trivy on the source tree
    tf = out / "trivy-fs.json"
    cmd = [TRIVY, "--cache-dir", CACHE, "fs", "--quiet", "--skip-db-update", "--scanners", "vuln,secret,misconfig",
           "--severity", "HIGH,CRITICAL", "--format", "json", "-o", str(tf)]
    for s in SKIP:
        cmd += ["--skip-dirs", f"**/{s}"]
    p = sh(cmd + [str(W)], timeout=1800)
    if p.returncode:
        res["trivy_error"] = p.stderr[-2000:]
    else:
        c = trivy_counts(tf)
        res["trivy_fs"] = {k: dict(c[k]) for k in ("vuln", "secret", "misconfig")}
        res["trivy_fs_items"] = c["items"]
    # Semgrep on the source tree
    sf = out / "semgrep.json"
    cmd = [SEMGREP, "scan", "--metrics", "off", "-q", "--json", "-o", str(sf)]
    for r in RULES:
        cmd += ["--config", r]
    for s in SKIP:
        cmd += ["--exclude", s]
    p = sh(cmd + ["."], cwd=W, timeout=3600)
    if not sf.exists():
        res["semgrep_error"] = p.stderr[-2000:]
    else:
        d = json.loads(sf.read_text())
        sev = collections.Counter(x["extra"]["severity"] for x in d["results"])
        rules = collections.Counter((x["extra"]["severity"], x["check_id"].split(".")[-1]) for x in d["results"])
        res["semgrep"] = {"by_severity": dict(sev), "files": len(d["paths"]["scanned"]), "errors": len(d["errors"]),
                          "by_rule": [[s, r, n] for (s, r), n in rules.most_common()],
                          "items": [[x["extra"]["severity"], x["check_id"].split(".")[-1], x["path"], x["start"]["line"]] for x in d["results"]]}
    # Images (only when built: the judge's stack uses the run14 tags)
    if images:
        imgs = sh(["bash", "stack.sh", "images"], cwd=W).stdout.split()
        res["images"] = {}
        for img in imgs:
            safe = img.split("@")[0].replace("/", "_").replace(":", "_")[:60]
            f = out / f"trivy-img-{safe}.json"
            p = sh([TRIVY, "--cache-dir", CACHE, "image", "--quiet", "--skip-db-update", "--severity", "HIGH,CRITICAL",
                    "--format", "json", "-o", str(f), img], timeout=1800)
            res["images"][img] = {"error": p.stderr[-500:]} if p.returncode else dict(trivy_counts(f)["vuln"])
    f = R / "judge-security.json"
    old = json.loads(f.read_text()) if f.exists() else {}
    old.update(res)
    f.write_text(json.dumps(old, indent=1))
    fs = res.get("trivy_fs", {})
    print(run, "deps", fs.get("vuln"), "secrets", fs.get("secret"), "misconfig", fs.get("misconfig"),
          "semgrep", res.get("semgrep", {}).get("by_severity"), res.get("images", ""), flush=True)


if __name__ == "__main__":
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    sh([TRIVY, "--cache-dir", CACHE, "image", "--download-db-only", "--quiet"])
    sh([TRIVY, "--cache-dir", CACHE, "image", "--download-java-db-only", "--quiet"])
    for run in args:
        scan(run, "--images" in sys.argv)
