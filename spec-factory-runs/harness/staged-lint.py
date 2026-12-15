#!/usr/bin/env python3
"""Lint check for a staged build: fast, deterministic checks of the source, each from a defect seen in earlier builds.

Usage: staged-lint.py <work dir> [rules file] [--json]
  - Semgrep rules (lint/semgrep-vm.yaml): upload slot released in finally (D92), problem+json on error paths
    (D158, D122); CSRF and open API paths as warnings.
  - hadolint on every Dockerfile: root as the last user (DL3002) and images without a pinned tag (DL3006, DL3007).
  - docker-compose: the backend has a health check on the liveness probe (D152); no privileged containers, no Docker
    socket mounts.
  - Silenced checks: nosemgrep, hadolint ignore, eslint-disable, broad @SuppressWarnings, skipped or disabled tests.
    Each must be justified in work/DEVIATIONS.md by naming the file.
Errors fail the gate; warnings are reported. Exit 1 if there is an error. Messages say the decision and the fix."""
import json, re, subprocess, sys
from pathlib import Path

W = Path(sys.argv[1]).resolve()
RULES = Path(sys.argv[2]) if len(sys.argv) > 2 and not sys.argv[2].startswith("--") else Path(__file__).with_name("lint") / "semgrep-vm.yaml"
SKIP = {"node_modules", "target", "dist", "build", ".git", ".venv", "__pycache__", ".mvn", "coverage", ".gradle"}
BIN = Path("/root/.local/bin")
findings = []   # (severity, where, message)

def files(pattern):
    for p in W.rglob(pattern):
        if not set(p.relative_to(W).parts) & SKIP and p.is_file(): yield p
def rel(p): return str(Path(p).resolve().relative_to(W)) if str(Path(p).resolve()).startswith(str(W)) else str(p)

# 1. Semgrep
try:
    r = subprocess.run([str(BIN / "semgrep"), "--metrics=off", "--quiet", "--disable-nosem", "--json", "--config", str(RULES),
                        *[f"--exclude={d}" for d in SKIP], str(W)], capture_output=True, text=True, timeout=600)
    for x in json.loads(r.stdout or "{}").get("results", []):
        sev = "error" if x["extra"]["severity"] == "ERROR" else "warning"
        findings.append((sev, f"{rel(x['path'])}:{x['start']['line']}", f"[{x['check_id'].split('.')[-1]}] {' '.join(x['extra']['message'].split())}"))
except Exception as e: findings.append(("error", "semgrep", f"could not run Semgrep: {e}"))

# 2. hadolint
HAD = {"DL3002": ("error", "The container runs as root. Add a non-root USER as the last USER of the final stage."),
       "DL3006": ("error", "A base image has no tag. Pin it to an exact version (a digest is better)."),
       "DL3007": ("error", "A base image uses :latest. Pin it to an exact version (a digest is better).")}
for df in files("Dockerfile*"):
    try:
        r = subprocess.run([str(BIN / "hadolint"), "--format", "json", "--no-fail", str(df)], capture_output=True, text=True, timeout=60)
        for x in json.loads(r.stdout or "[]"):
            if x["code"] in HAD: findings.append((HAD[x["code"]][0], f"{rel(df)}:{x['line']}", f"[hadolint {x['code']}] {HAD[x['code']][1]}"))
    except Exception as e: findings.append(("warning", rel(df), f"could not run hadolint: {e}"))

# 3. docker-compose
for cf in [p for p in files("*compose*.y*ml")]:
    try:
        import yaml
        doc = yaml.safe_load(cf.read_text()) or {}
    except Exception as e:
        findings.append(("error", rel(cf), f"not valid YAML: {e}")); continue
    for name, svc in (doc.get("services") or {}).items():
        svc = svc or {}
        if svc.get("privileged"): findings.append(("error", f"{rel(cf)} service {name}", "privileged: true. No service needs it; remove it."))
        for v in svc.get("volumes") or []:
            if "docker.sock" in str(v): findings.append(("error", f"{rel(cf)} service {name}", "mounts the Docker socket, which gives the container root on the host. Remove it."))
        if "backend" in name and "store-down" not in name:
            hc = json.dumps(svc.get("healthcheck") or {})
            if not svc.get("healthcheck"): findings.append(("error", f"{rel(cf)} service {name}", "D152: the backend has no container health check. Use the liveness probe on the management port (/actuator/health/liveness)."))
            elif "liveness" not in hc: findings.append(("error", f"{rel(cf)} service {name}", "D152: the backend's health check must use the liveness probe on the management port (/actuator/health/liveness), which does not depend on the store, so the backend stays healthy while the store is down."))
        img = str(svc.get("image") or "")
        if img and not svc.get("build") and "@sha256:" not in img:
            findings.append(("warning", f"{rel(cf)} service {name}", f"image {img} is not pinned by digest."))

# 4. Silenced checks
SUP = re.compile(r"nosemgrep|hadolint\s+ignore|eslint-disable|@SuppressWarnings\(\s*\{?\s*\"(?!unchecked\"|rawtypes\"|serial\"|deprecation\")"
                 r"|@Disabled\b|@Ignore\b|\b(it|test|describe)\.skip\(|\bxit\(|\bxdescribe\(|@pytest\.mark\.skip|assumeTrue\(\s*false")
dev = (W / "DEVIATIONS.md").read_text(errors="ignore") if (W / "DEVIATIONS.md").exists() else ""
exts = {".java", ".kt", ".ts", ".tsx", ".js", ".jsx", ".vue", ".py", ".yaml", ".yml", ".properties"} | {""}
for p in W.rglob("*"):
    if set(p.relative_to(W).parts) & SKIP or not p.is_file() or (p.suffix not in exts and not p.name.startswith("Dockerfile")): continue
    try: text = p.read_text(errors="ignore")
    except Exception: continue
    for i, line in enumerate(text.splitlines(), 1):
        m = SUP.search(line)
        if m and p.name not in dev and rel(p) not in dev:
            findings.append(("error", f"{rel(p)}:{i}", f"a check or test is silenced ('{m.group(0).strip()}'). Fix the cause instead, or justify it in DEVIATIONS.md by naming this file."))

errors = [f for f in findings if f[0] == "error"]; warnings = [f for f in findings if f[0] == "warning"]
if "--json" in sys.argv:
    print(json.dumps({"errors": len(errors), "warnings": len(warnings), "findings": findings}))
else:
    print(f"lint: {len(errors)} errors, {len(warnings)} warnings")
    for sev, where, msg in errors + warnings: print(f"- {sev.upper()} {where}: {msg}")
sys.exit(1 if errors else 0)
