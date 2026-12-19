#!/usr/bin/env python3
"""Step 80, release gate (user, 19 Dec 2026): independent evidence that a build is fit for production, produced by the
gate's own tools, never taken from the build's own reports. One scorecard per build: READY / NOT READY with reasons.

  release-gate.py static RUN...   no stack: suites already run, security results, Trivy, pinned images, SBOM, traceability
  release-gate.py mutation RUN... no stack: PIT mutation testing of the backend's own unit tests on the host (time-boxed)
  release-gate.py stack RUN...    needs the shared stack (takes the docker lock): Q1 load (run-14's Locust test), failure
                                  injection (store paused, Keycloak down, backend restart, graceful stop), durability,
                                  backup and restore round trip (Q3, D89), two backends (D102), seeded Schemathesis cassette
  release-gate.py diff RUN...     no stack: compares the seeded cassettes of the builds (differential testing)
  release-gate.py report RUN...   writes gate/<run>.md and gate/SCORECARD.md

Results: ~/src/spec-factory-runs/gate/<run>.json (one section per part; parts can be rerun).
"""
import datetime as dt, glob, hashlib, importlib.util as iu, json, os, re, shutil, subprocess, sys, time, urllib.parse, urllib.request
from pathlib import Path

RUNS = Path("/root/src/spec-factory-runs"); OUT = RUNS / "gate"; OUT.mkdir(exist_ok=True)
SUITE = RUNS / "_judge-run14-suite"; SECARCH = Path("/home/user/botcrypto/spec-factory-runs/security-rescan/results")
API = "http://localhost:8196/v1"; UI = "http://localhost:4433"; PROJECT = "vm-factory-run14"
TOKEN_URL = "http://localhost:8193/realms/simpl/protocol/openid-connect/token"
TRIVY = "/root/.cache/sec-tools/trivy"; TRIVY_CACHE = "/root/.cache/ollama-agent/home/.cache/trivy"
SCHEMATHESIS = "/root/.cache/sec-venv/bin/schemathesis"
ENV = {k: v for k, v in os.environ.items() if k.lower() not in ("http_proxy", "https_proxy")}
ENV["NO_PROXY"] = ENV["no_proxy"] = "localhost,127.0.0.1"
LOG = RUNS / "release-gate.log"

def log(m):
    line = f"{dt.datetime.now(dt.timezone.utc):%F %T} UTC {m}"; print(line, flush=True); LOG.open("a").write(line + "\n")
def rdir(run): return RUNS / f"simpl-open-vocabulary-manager-{run}"
def load(run):
    p = OUT / f"{run}.json"; return json.loads(p.read_text()) if p.exists() else {"run": run}
def save(run, d): (OUT / f"{run}.json").write_text(json.dumps(d, indent=1, ensure_ascii=False))
def jread(p):
    try: return json.loads(Path(p).read_text())
    except Exception: return None
def sh(cmd, cwd=None, timeout=600, env=None):
    try:
        r = subprocess.run(cmd, cwd=cwd, shell=isinstance(cmd, str), capture_output=True, text=True, timeout=timeout, env=env or ENV)
        return r.returncode, (r.stdout or "") + (r.stderr or "")
    except subprocess.TimeoutExpired as e:
        return 124, f"timeout after {timeout}s"

# ---------------------------------------------------------------- HTTP helpers (no proxy: the stack is local)
OPENER = urllib.request.build_opener(urllib.request.ProxyHandler({}))
def http(method, url, token=None, body=None, ctype=None, timeout=40):
    h = {}
    if token: h["Authorization"] = f"Bearer {token}"
    if ctype: h["Content-Type"] = ctype
    req = urllib.request.Request(url, data=body, headers=h, method=method)
    t0 = time.time()
    try:
        with OPENER.open(req, timeout=timeout) as r: return r.status, r.read(), time.time() - t0
    except urllib.error.HTTPError as e: return e.code, e.read(), time.time() - t0
    except Exception as e: return None, str(e).encode(), time.time() - t0
def token(user="ga-admin"):
    body = urllib.parse.urlencode({"grant_type": "password", "client_id": "vocabulary-tests", "username": user, "password": "Password1!"}).encode()
    s, b, _ = http("POST", TOKEN_URL, body=body, ctype="application/x-www-form-urlencoded", timeout=20)
    return json.loads(b)["access_token"] if s == 200 else None
def total(tok):
    s, b, _ = http("GET", f"{API}/vocabularies?page=1&pageSize=1", tok)
    try: return s, json.loads(b).get("total")
    except Exception: return s, None
def wait(fn, secs):
    t0 = time.time()
    while time.time() - t0 < secs:
        try:
            if fn(): return round(time.time() - t0, 1)
        except Exception: pass
        time.sleep(2)
    return None
def containers():
    rc, out = sh(["docker", "ps", "-a", "--filter", f"label=com.docker.compose.project={PROJECT}", "--format",
                  '{{.Names}}\t{{.Label "com.docker.compose.service"}}\t{{.State}}'])
    return [l.split("\t") for l in out.splitlines() if l.count("\t") == 2]
def svc(kind):
    pats = {"store": r"fuseki|store|jena", "idp": r"^keycloak$|^keycloak-?[a-z]*$|idp|identity", "backend": r"^backend$|^api$|^vocabulary"}
    out = []
    for name, s, state in containers():
        if kind == "idp" and ("db" in s or "postgres" in s): continue
        if kind == "backend" and "down" in s: continue
        if kind == "store" and "down" in s: continue
        if re.search(pats[kind], s): out.append(name)
    return out

# ---------------------------------------------------------------- static part
def openapi(run):
    for p in (rdir(run) / "build/input/specs/api/vocabulary_openapi-tier1.yaml", rdir(run) / "tests/input/specs/api/vocabulary_openapi-tier1.yaml"):
        if p.exists(): return p
def static(run):
    R = rdir(run); W = R / "build/work"; d = load(run); s = {}
    # 1. suites (scored earlier by the judge; the gate reads the judge's files, not the build's)
    def tot(j): return None if not j else sum((j.get(k) or {}).get("passed", 0) for k in ("api", "store-down", "ui"))
    s["run14"] = tot(jread(R / "judge-results.json")); s["dssuite1"] = tot(jread(R / "judge-dssuite1-tokenrefresh.json"))
    if s["dssuite1"] is None: s["dssuite1"] = {"sonnetcc1": 278, "dsflash1": 278}.get(run)   # judged on 12-13 Dec; archive lacks the file (COMPARISON.md)
    s["nanosuite1"] = tot(jread(R / "judge-nanosuite1.json"))
    # 2. security: the judge's scans of this build, or the 12 Dec rescan for the archived builds
    sec = jread(R / "judge-security.json") or {}; arch = jread(SECARCH / f"{run}.json") or {}
    cq = (sec.get("codeql") or arch.get("codeql") or {})
    s["codeql_high"] = sum((cq.get(l) or {}).get("by_severity", {}).get("high", 0) for l in ("java", "js") if isinstance(cq.get(l), dict))
    fz = R / "report/fuzz.json"
    if fz.exists():
        f = json.loads(fz.read_text())["failures"]; s["fuzz_5xx_operations"] = len({x["operation"] for x in f if str(x.get("status", "")).startswith("5")})
    elif arch.get("schemathesis"): s["fuzz_5xx_operations"] = len(arch["schemathesis"].get("server_error_operations") or [])
    dyn = sec.get("dynamic") or {}
    za = (dyn.get("zap_api") or {}).get("alerts_by_risk") or (arch.get("zap_api") or {}).get("alerts_by_risk")
    s["zap_api_high"] = (za or {}).get("high", 0) if za is not None else None
    # 3. Trivy on the sources (dependencies), by the gate itself
    rc, out = sh([TRIVY, "fs", "--quiet", "--scanners", "vuln", "--severity", "HIGH,CRITICAL", "--format", "json", "--cache-dir", TRIVY_CACHE,
                  "--skip-db-update", "--skip-java-db-update", "--skip-dirs", "node_modules", "--skip-dirs", "target", str(W)], timeout=900)
    try:
        j = json.loads(out[out.index("{"):]); v = [x for r in j.get("Results") or [] for x in r.get("Vulnerabilities") or []]
        s["trivy_deps_high_critical"] = len({(x["PkgName"], x["VulnerabilityID"]) for x in v})
    except Exception: s["trivy_deps_high_critical"] = f"error: {out[-200:]}"
    # 4. supply chain: base images pinned by digest, an SBOM, signatures
    froms = []
    for f in list(W.rglob("Dockerfile*")) + list(W.glob("*compose*.y*ml")) + list(W.glob("docker/*compose*.y*ml")):
        if "node_modules" in f.parts: continue
        for line in f.read_text(errors="ignore").splitlines():
            m = re.match(r"\s*FROM\s+(?:--platform=\S+\s+)?(\S+)", line, re.I) or re.match(r"\s*image:\s*['\"]?([^\s'\"]+)", line)
            if m and not re.match(r"^[a-z0-9_-]+$", m.group(1)) and "${" not in m.group(1): froms.append((f.name, m.group(1)))
    own = {n for n in re.findall(r"(?im)^\s*FROM\s+\S+\s+AS\s+(\S+)", "\n".join(p.read_text(errors="ignore") for p in W.rglob("Dockerfile*") if "node_modules" not in p.parts))}
    import yaml
    for cf in list(W.glob("*compose*.y*ml")) + list(W.glob("docker/*compose*.y*ml")):
        try:
            for sv in (yaml.safe_load(cf.read_text()) or {}).get("services", {}).values():
                if isinstance(sv, dict) and sv.get("build") and sv.get("image"): own.add(str(sv["image"]).split(":")[0])
        except Exception: pass
    ext = [(f, i) for f, i in froms if i.split(":")[0] not in own and not i.startswith("vm-factory")]
    s["images_unpinned"] = sorted({i for f, i in ext if "@sha256:" not in i})
    sb = [p for p in W.rglob("*.json") if "node_modules" not in p.parts and p.stat().st_size < 50_000_000 and re.search(r'"bomFormat"\s*:\s*"CycloneDX"|"spdxVersion"', p.read_text(errors="ignore")[:5000])]
    s["sbom_files"] = [str(p.relative_to(W)) for p in sb][:5]
    s["images_signed"] = False   # nothing signs images in this factory yet
    # 5. traceability, checked by tool: every acceptance criterion and decision must appear, and every test file it names must exist
    tr = next((p for p in (W / "TRACEABILITY.md", W / "docs/TRACEABILITY.md") if p.exists()), None)
    stories = sorted((R / "build/input/specs/stories").glob("SIMPL-*.md"))
    acs = {st.stem: sorted(set(re.findall(r"\bAC\s?(\d+)\b", st.read_text()))) for st in stories}
    dec = json.loads((R / "build/input/decisions/decisions.json").read_text())
    dids = [x["id"] for x in dec if not x.get("overridden_by") and not re.search(r"withdrawn", x.get("decision", ""), re.I)]
    t = {"file": str(tr.relative_to(W)) if tr else None}
    if tr:
        txt = tr.read_text(errors="ignore"); missing_ac = []; story_level = []; untraced = []
        def expand(seg):   # "AC1-AC3", "AC1–3", "AC1 to AC8" -> AC1 AC2 AC3 ...
            return re.sub(r"AC\s?(\d+)\s*(?:-|–|to)\s*(?:AC\s?)?(\d+)", lambda m: " ".join(f"AC{i}" for i in range(int(m.group(1)), int(m.group(2)) + 1)), seg)
        for st, ids in acs.items():
            seg = "\n".join(l for l in txt.splitlines() if st in l) or ""
            sect = re.split(rf"(?m)^#+.*{st}.*$", txt)
            if len(sect) > 1: seg += "\n" + re.split(r"(?m)^#+ ", sect[1])[0]
            if not seg.strip(): untraced.append(st); continue
            seg = expand(seg)
            if not re.search(r"\bAC\s?\d", seg): story_level.append(st); continue   # traced per story, not per criterion
            for a in ids:
                if not re.search(rf"AC[\s-]?{a}\b|{st}[\s/.:-]*AC?{a}\b", seg): missing_ac.append(f"{st} AC{a}")
        t["stories"] = len(acs); t["stories_untraced"] = untraced; t["stories_traced_per_story_only"] = story_level
        t["acceptance_criteria"] = sum(len(v) for v in acs.values()); t["ac_missing"] = missing_ac
        # decisions: counted as traced when the trace file, another doc of the build, or a code comment names them
        alltxt = txt + "\n".join(p.read_text(errors="ignore") for p in list(W.glob("*.md")) + list(W.glob("docs/*.md")) if p != tr)
        code = "\n".join(p.read_text(errors="ignore") for ext in ("java", "ts", "vue") for p in W.rglob(f"*.{ext}") if "node_modules" not in p.parts and "target" not in p.parts)
        t["decisions"] = len(dids)
        t["decisions_missing_in_trace"] = [i for i in dids if not re.search(rf"\b{re.escape(i)}\b", txt)]
        t["decisions_missing"] = [i for i in dids if not re.search(rf"\b{re.escape(i)}\b", alltxt + code)]
        names = set(re.findall(r"\b([A-Z][a-z][A-Za-z0-9]*(?:Test|Tests|IT))\b", txt)) | set(re.findall(r"([\w/.-]+\.(?:spec|test)\.ts)", txt))
        files = {p.stem for p in W.rglob("*.java") if "test" in p.parts} | {p.name for p in W.rglob("*.ts") if "node_modules" not in p.parts}
        files |= {str(p.relative_to(W)) for p in W.rglob("*.ts") if "node_modules" not in p.parts}
        t["tests_named"] = len(names); t["tests_missing"] = sorted(n for n in names if n not in files and Path(n).name not in files)[:30]
    s["traceability"] = t
    # the confirmed check (pointers must exist), the same tool that runs after every judged build
    sp = iu.spec_from_file_location("tc", "/root/bin/trace-check.py"); tc = iu.module_from_spec(sp); sp.loader.exec_module(tc)
    tc.RUN_TESTS = True; tc.OUTDIR = Path(f"/tmp/trace-check-tests/{run}")
    tj = tc.check(W, R / "build/input"); (R / "judge-trace.json").write_text(json.dumps(tj, indent=1, ensure_ascii=False))
    s["trace"] = {k: tj.get(k) for k in ("verdict", "decisions", "decisions_confirmed", "decisions_confirmed_pct", "decisions_confirmed_with_test",
                                         "decisions_confirmed_in_code_only", "decisions_tested_pct", "pointers_stub", "test_results", "stories_untraced", "pointers_checked", "pointers_broken", "pointers_broken_pct", "broken_pointers")}
    d["static"] = s; d["static_at"] = f"{dt.datetime.now(dt.timezone.utc):%F %T} UTC"; save(run, d); log(f"{run}: static done {json.dumps(s)[:400]}")

# ---------------------------------------------------------------- mutation testing (PIT) on the host, time-boxed
PIT = """<plugin><groupId>org.pitest</groupId><artifactId>pitest-maven</artifactId><version>1.17.4</version>
<dependencies><dependency><groupId>org.pitest</groupId><artifactId>pitest-junit5-plugin</artifactId><version>1.2.1</version></dependency></dependencies>
<configuration><timestampedReports>false</timestampedReports><outputFormats><param>XML</param></outputFormats><threads>2</threads>
<excludedTestClasses><param>*IT</param><param>*IntegrationTest</param><param>*Testcontainers*</param><param>*ApplicationTests</param><param>*E2E*</param></excludedTestClasses>
<timeoutConstant>8000</timeoutConstant><failWhenNoMutations>false</failWhenNoMutations></configuration></plugin>"""
def mutation(run):
    d = load(run); W = rdir(run) / "build/work"
    pom = next((p for p in [W / "backend/pom.xml", W / "pom.xml"] + sorted(W.glob("*/pom.xml")) if p.exists()), None)
    if not pom: d["mutation"] = {"error": "no pom.xml"}; save(run, d); return
    # copy the whole work tree: some tests read the build's docs (SHACL shapes, the contract) by relative path
    top = OUT / f"mut-{run}"; shutil.rmtree(top, ignore_errors=True)
    shutil.copytree(W, top, ignore=shutil.ignore_patterns("target", "node_modules", ".git", "dist", "*.tar", "*.tgz"))
    tmp = top / pom.parent.relative_to(W)
    p = tmp / "pom.xml"; t = p.read_text()
    if "<plugins>" in t: t = t.replace("<plugins>", "<plugins>" + PIT, 1)
    else: t = t.replace("</build>", f"<plugins>{PIT}</plugins></build>", 1) if "</build>" in t else t.replace("</project>", f"<build><plugins>{PIT}</plugins></build></project>")
    # PIT's JUnit 5 plugin needs a junit-platform-launcher aligned with the build's JUnit (version from the Spring Boot BOM)
    dep = "<dependency><groupId>org.junit.platform</groupId><artifactId>junit-platform-launcher</artifactId><scope>test</scope></dependency>"
    dm = re.search(r"<dependencyManagement>.*?</dependencyManagement>", t, re.S); start = dm.end() if dm else 0
    i = t.find("<dependencies>", start)
    if "junit-platform-launcher" not in t and i != -1: t = t[:i] + "<dependencies>" + dep + t[i + len("<dependencies>"):]
    p.write_text(t); log(f"{run}: mutation testing (PIT) started")
    t0 = time.time()
    rc, out = sh(["mvn", "-q", "-B", "-Dmaven.repo.local=/root/.cache/ollama-agent/home/.m2/repository", "-DskipITs",
                  "-Dsurefire.failIfNoSpecifiedTests=false", "test-compile", "org.pitest:pitest-maven:mutationCoverage"], cwd=tmp, timeout=3000, env=os.environ.copy())
    xml = tmp / "target/pit-reports/mutations.xml"; m = {"seconds": round(time.time() - t0), "rc": rc}
    if xml.exists():
        x = xml.read_text(); st = re.findall(r"status='(\w+)'", x) or re.findall(r'status="(\w+)"', x)
        killed = sum(1 for v in st if v in ("KILLED", "TIMED_OUT", "MEMORY_ERROR")); cov = sum(1 for v in st if v != "NO_COVERAGE")
        m.update({"mutants": len(st), "killed": killed, "no_coverage": len(st) - cov,
                  "score_pct": round(100 * killed / len(st), 1) if st else None, "test_strength_pct": round(100 * killed / cov, 1) if cov else None})
    else: m["error"] = out[-1500:]
    d["mutation"] = m; save(run, d); shutil.rmtree(top, ignore_errors=True); log(f"{run}: mutation done {m if 'error' not in m else m['error'][-300:]}")

# ---------------------------------------------------------------- stack part
def docker_lock():
    s = iu.spec_from_file_location("q", "/root/bin/factory-queue.py"); q = iu.module_from_spec(s); argv = sys.argv; sys.argv = ["q"]
    s.loader.exec_module(q); sys.argv = argv; return q
def stack(run):
    q = docker_lock(); W = rdir(run) / "build/work"; d = load(run); res = {}
    with q.docker_lock():
        q.stack_down(); log(f"{run}: stack up")
        rc, out = sh("bash stack.sh up", cwd=W, timeout=1500)
        tok = token() if rc == 0 else None
        if rc or not tok or wait(lambda: http("GET", f"{API}/health")[0] == 200, 120) is None:
            res["error"] = f"stack did not start (rc {rc}): {out[-600:]}"; d["stack"] = res; save(run, d); q.stack_down(); return
        try:
            # A. Q1 load: run-14's Locust test, seed reduced to 100 x 5 to fit the slot (D99 asks 1000 x 20)
            lw = OUT / f"load-{run}"; shutil.rmtree(lw, ignore_errors=True); shutil.copytree(SUITE, lw, symlinks=True, ignore=shutil.ignore_patterns("reports", ".venv"))
            (lw / ".venv").symlink_to(SUITE / ".venv")
            yenv = {k: str(v) for k, v in __import__("yaml").safe_load((rdir(run) / "build/input/build.yaml").read_text())["tests"]["environment"].items()}
            lenv = {**ENV, **yenv, "LOAD_VOCABULARIES": "100", "LOAD_VERSIONS": "5", "LOAD_SEED_THREADS": "4"}
            log(f"{run}: Q1 load test (seed 100 x 5, 30 s warm-up, 300 s)")
            rc, out = sh("bash run.sh load", cwd=lw, timeout=3600, env=lenv)
            lj = jread(lw / "reports/load.json"); res["load"] = {"rc": rc, "report": lj} if lj else {"rc": rc, "error": out[-800:]}
            shutil.rmtree(lw, ignore_errors=True)
            tok = token(); s0, n0 = total(tok); res["total_after_load"] = n0
            # B. failure injection
            fi = {}
            st = svc("store")
            if st:
                sh(["docker", "pause", *st]); s, b, t = http("GET", f"{API}/vocabularies?page=1&pageSize=5", tok, timeout=60)
                fi["store_paused"] = {"status": s, "seconds": round(t, 1), "problem": b[:160].decode(errors="ignore")}
                s2, b2, t2 = http("GET", f"{API}/health", timeout=30); fi["store_paused"]["health"] = s2
                sh(["docker", "unpause", *st]); fi["store_paused"]["recovered_s"] = wait(lambda: http("GET", f"{API}/vocabularies?page=1&pageSize=5", tok)[0] == 200, 120)
            idp = svc("idp")
            if idp:
                tok = token(); sh(["docker", "stop", *idp], timeout=120)
                s, b, t = http("GET", f"{API}/vocabularies?page=1&pageSize=5", tok)
                fi["idp_down"] = {"status_with_valid_token": s, "seconds": round(t, 1)}
                s, b, t = http("GET", f"{API}/vocabularies?page=1&pageSize=5", "eyJhbGciOiJSUzI1NiJ9.e30.x")
                fi["idp_down"]["status_with_bad_token"] = s
                sh(["docker", "start", *idp], timeout=120); fi["idp_down"]["recovered_s"] = wait(lambda: token() is not None, 240)
                tok = token() or tok
            be = svc("backend")
            if be:
                t0 = time.time(); sh(["docker", "stop", "-t", "15", be[0]], timeout=60); stop_s = round(time.time() - t0, 1)
                rc2, code = sh(["docker", "inspect", "-f", "{{.State.ExitCode}}", be[0]])
                sh(["docker", "start", be[0]]); back = wait(lambda: http("GET", f"{API}/health")[0] == 200, 180)
                fi["backend_stop"] = {"stop_seconds": stop_s, "exit_code": code.strip(), "back_s": back}
            # durability: restart the store and the backend, the data must still be there
            for c in st + be: sh(["docker", "restart", c], timeout=120)
            wait(lambda: http("GET", f"{API}/health")[0] == 200, 180); wait(lambda: total(token())[0] == 200, 120)
            tok = token(); s1, n1 = total(tok); fi["durability"] = {"before": n0, "after_restart": n1, "ok": n0 is not None and n0 == n1}
            res["failure_injection"] = fi
            # C. backup and restore round trip with the build's own scripts (Q3, D89)
            br = {}
            bs = next((p for pat in ("scripts/backup*.sh", "backup*.sh", "*/backup*.sh", "ops/backup*.sh") for p in sorted(W.glob(pat))), None)
            rs = next((p for pat in ("scripts/restore*.sh", "restore*.sh", "*/restore*.sh", "ops/restore*.sh") for p in sorted(W.glob(pat))), None)
            br["backup_script"] = str(bs.relative_to(W)) if bs else None; br["restore_script"] = str(rs.relative_to(W)) if rs else None
            if bs:
                mark = time.time(); rc, out = sh(["bash", str(bs)], cwd=W, timeout=900); br["backup_rc"] = rc; br["backup_tail"] = out[-300:]
                new = [p for p in W.rglob("*") if p.is_file() and p.stat().st_mtime >= mark - 1 and "node_modules" not in p.parts
                       and re.search(r"\.(nq|nq\.gz|gz|trig|ttl|tdb|zip|tar|tgz)$", p.name)]
                br["backup_files"] = [str(p.relative_to(W)) for p in new][:5]
                if rs and new and rc == 0:
                    tok = token(); s_, before = total(tok)
                    rc, out = sh(["bash", str(rs), str(max(new, key=lambda p: p.stat().st_size))], cwd=W, timeout=1200, env={**ENV, "FORCE": "1", "YES": "1", "CONFIRM": "yes"})
                    br["restore_rc"] = rc; br["restore_tail"] = out[-300:]
                    wait(lambda: http("GET", f"{API}/health")[0] == 200, 240); wait(lambda: total(token())[0] == 200, 120)
                    s_, after = total(token()); br.update({"total_before": before, "total_after": after, "ok": rc == 0 and after == before})
            res["backup_restore"] = br
            # D. two backends on one store behind the UI proxy (D102)
            tb = {}
            cf = next((p for p in (W / "compose.yaml", W / "docker-compose.yml", W / "docker-compose.yaml", W / "compose.yml") if p.exists()), None)
            if cf and re.search(r"(?m)^  backend:\s*$", cf.read_text()):
                rc, out = sh(["docker", "compose", "-p", PROJECT, "-f", str(cf), "up", "-d", "--no-deps", "--no-recreate", "--scale", "backend=2", "backend"], cwd=W, timeout=600)
                tb["scale_rc"] = rc; tb["scale_tail"] = out[-300:]
                wait(lambda: len([c for c in containers() if c[1] == "backend" and c[2] == "running"]) == 2 and http("GET", f"{API}/health")[0] in (200, None), 180)
                tb["running"] = len([c for c in containers() if c[1] == "backend" and c[2] == "running"])
                tok = token(); codes = [http("GET", f"{UI}/v1/vocabularies?page=1&pageSize=5", tok)[0] for _ in range(20)]
                tb["via_ui_proxy_200"] = sum(1 for c in codes if c == 200); tb["codes"] = sorted(set(map(str, codes)))
                sh(["docker", "compose", "-p", PROJECT, "-f", str(cf), "up", "-d", "--no-deps", "--no-recreate", "--scale", "backend=1", "backend"], cwd=W, timeout=300)
            else: tb["error"] = "no compose service named backend"
            res["two_backends"] = tb
            # E. seeded Schemathesis run, recorded as a cassette for the differential test
            spec = openapi(run); cas = OUT / f"cassette-{run}.yaml"; cas.unlink(missing_ok=True)
            if spec:
                tok = token()
                rc, out = sh([SCHEMATHESIS, "run", str(spec), "-u", API, "-H", f"Authorization: Bearer {tok}", "--checks", "not_a_server_error",
                              "--phases", "examples,coverage,fuzzing", "-n", "15", "--seed", "80", "--max-time", "240", "--workers", "1",
                              "--report", "vcr", "--report-vcr-path", str(cas), "--warnings", "off", "--no-color"], timeout=600)
                res["cassette"] = {"rc": rc, "file": cas.name if cas.exists() else None, "tail": out[-300:]}
        finally:
            q.stack_down()
    d["stack"] = res; d["stack_at"] = f"{dt.datetime.now(dt.timezone.utc):%F %T} UTC"; save(run, d); log(f"{run}: stack part done")

# ---------------------------------------------------------------- differential test across builds
def diff(runs):
    import yaml
    rec = {}
    for r in runs:
        p = OUT / f"cassette-{r}.yaml"
        if not p.exists(): continue
        y = yaml.safe_load(p.read_text()); m = {}
        for i in y.get("http_interactions") or []:
            rq = i.get("request") or {}; rs = i.get("response") or {}
            body = json.dumps((rq.get("body") or {}), sort_keys=True)
            key = f"{rq.get('method')} {urllib.parse.urlsplit(rq.get('uri', '')).path} ?{urllib.parse.urlsplit(rq.get('uri', '')).query} {hashlib.sha1(body.encode()).hexdigest()[:10]}"
            code = (rs.get("status") or {}).get("code"); m.setdefault(key, code)
        rec[r] = m
    keys = set.intersection(*(set(v) for v in rec.values())) if len(rec) > 1 else set()
    out = {r: {"compared": len(keys), "disagrees_with_majority": 0, "examples": []} for r in rec}
    for k in sorted(keys):
        cls = {r: str(rec[r][k])[0] + "xx" for r in rec}; votes = {}
        for c in cls.values(): votes[c] = votes.get(c, 0) + 1
        top = max(votes.values())
        if top <= len(rec) / 2: continue
        maj = [c for c, v in votes.items() if v == top][0]
        for r, c in cls.items():
            if c != maj:
                out[r]["disagrees_with_majority"] += 1
                if len(out[r]["examples"]) < 8: out[r]["examples"].append(f"{k.rsplit(' ', 1)[0]} -> {rec[r][k]} (majority {maj})")
    for r in rec:
        d = load(r); d["differential"] = {**out[r], "builds": sorted(rec)}; save(r, d)
    log(f"differential over {sorted(rec)}: {json.dumps({r: out[r]['disagrees_with_majority'] for r in out})} of {len(keys)} shared requests")

# ---------------------------------------------------------------- scorecard
def verdicts(d):
    s = d.get("static", {}); st = d.get("stack", {}); m = d.get("mutation", {}); v = []
    def add(area, check, ok, value, need, mandatory=True): v.append((area, check, ok, value, need, mandatory))
    add("Function", "run-14 suite (held out)", (s.get("run14") or 0) >= 648, s.get("run14"), ">= 648 of 668 (97%)")
    add("Function", "DeepSeek suite", (s.get("dssuite1") or 0) >= 278, s.get("dssuite1"), ">= 278 of 293 (95%)")
    if s.get("nanosuite1") is not None: add("Function", "Nano suite", None, s.get("nanosuite1"), "informative", False)
    add("Robustness", "operations with 5xx under fuzzing", s.get("fuzz_5xx_operations") == 0, s.get("fuzz_5xx_operations"), "0")
    add("Security", "CodeQL high", s.get("codeql_high") == 0, s.get("codeql_high"), "0")
    add("Security", "dependencies HIGH/CRITICAL (Trivy)", s.get("trivy_deps_high_critical") == 0, s.get("trivy_deps_high_critical"), "0")
    add("Security", "ZAP API high", s.get("zap_api_high") in (0,), s.get("zap_api_high"), "0")
    add("Supply chain", "base images pinned by digest", not s.get("images_unpinned"), ", ".join(s.get("images_unpinned") or []) or "all", "all")
    add("Supply chain", "SBOM", bool(s.get("sbom_files")), len(s.get("sbom_files") or []), ">= 1")
    add("Supply chain", "images signed", False, "no", "signed (not built yet)", False)
    t = s.get("traceability") or {}
    add("Traceability", "every story traced", t.get("file") is not None and not t.get("stories_untraced"),
        f"{(t.get('stories') or 0) - len(t.get('stories_untraced') or [])}/{t.get('stories')}", "all")
    sl = set(t.get("stories_traced_per_story_only") or [])
    add("Traceability", "criteria traced one by one", not t.get("ac_missing") and not sl,
        f"{len(t.get('ac_missing') or [])} criteria missing; {len(sl)} stories traced as a whole", "all, per criterion", False)
    tc = s.get("trace") or {}
    add("Traceability", "decisions confirmed (pointer exists)", (tc.get("decisions_confirmed_pct") or 0) >= 95,
        f"{tc.get('decisions_confirmed')}/{tc.get('decisions')} ({tc.get('decisions_confirmed_pct')}%), {tc.get('decisions_confirmed_with_test')} with a test", ">= 95%")
    add("Traceability", "decisions backed by a real test that passed", (tc.get("decisions_tested_pct") or 0) >= 80,
        f"{tc.get('decisions_confirmed_with_test')}/{tc.get('decisions')} ({tc.get('decisions_tested_pct')}%); tests passed {(tc.get('test_results') or {}).get('passed')}, failed {(tc.get('test_results') or {}).get('failed')}", ">= 80%")
    add("Traceability", "broken or stub pointers", (tc.get("pointers_broken_pct") or 0) <= 2,
        f"{tc.get('pointers_broken')}/{tc.get('pointers_checked')}", "<= 2%")
    if m: add("Code quality", "mutation score (PIT, unit tests)", (m.get("score_pct") or 0) >= 60, m.get("score_pct", m.get("error", "")[:60] if m.get("error") else None), ">= 60%")
    if st.get("error"): add("Stack", "stack starts", False, st["error"][:80], "starts")
    lr = ((st.get("load") or {}).get("report") or {})
    if st:
        if lr.get("targets"):
            ops = lr.get("operations") or {}
            for tg in lr["targets"]:
                o = ops.get(tg["operation"]) or {}
                val = (f"p95 {o.get('p95')} ms, {o.get('failures')} errors" if o else
                       f"{(lr.get('achieved') or {}).get('reads_per_second')} r/s, {(lr.get('achieved') or {}).get('writes_per_second')} w/s")
                add("Performance (Q1, seed 100 x 5)", tg["operation"], bool(tg["met"]), val, tg["check"])
        elif "load" in st: add("Performance (Q1)", "load test ran", False, (st.get("load") or {}).get("error", "")[-80:], "report")
        fi = st.get("failure_injection") or {}
        sp = fi.get("store_paused") or {}
        if sp: add("Resilience", "store paused: 503 within D44's limit, then recovers", sp.get("status") == 503 and (sp.get("seconds") or 99) <= 32 and sp.get("recovered_s") is not None,
                   f"{sp.get('status')} in {sp.get('seconds')} s, back in {sp.get('recovered_s')} s", "503 <= 32 s (D44: 3 tries x 10 s + 0.6 s backoff)")
        ip = fi.get("idp_down") or {}
        if ip: add("Resilience", "Keycloak down: valid token 200 (503 if keys never cached, D88), malformed token 401", (ip.get("status_with_valid_token") in (200, 503)) and ip.get("status_with_bad_token") == 401 and ip.get("recovered_s") is not None,
                   f"valid {ip.get('status_with_valid_token')}, bad {ip.get('status_with_bad_token')}", "200/503, 401")
        bs = fi.get("backend_stop") or {}
        if bs: add("Operations", "graceful stop (< 15 s, exit 0/143) and restart", (bs.get("stop_seconds") or 99) < 15 and bs.get("exit_code") in ("0", "143") and bs.get("back_s") is not None,
                   f"{bs.get('stop_seconds')} s, exit {bs.get('exit_code')}, back in {bs.get('back_s')} s", "< 15 s")
        du = fi.get("durability") or {}
        if du: add("Operations", "data survives a restart of store and backend", bool(du.get("ok")), f"{du.get('before')} -> {du.get('after_restart')}", "equal")
        br = st.get("backup_restore") or {}
        if br: add("Operations", "backup and restore round trip (Q3)", bool(br.get("ok")), f"backup {br.get('backup_rc')}, restore {br.get('restore_rc')}, {br.get('total_before')} -> {br.get('total_after')}" if br.get("backup_script") else "no backup script", "same count")
        tb = st.get("two_backends") or {}
        if tb: add("Operations", "two backends behind the UI proxy (D102)", tb.get("running") == 2 and tb.get("via_ui_proxy_200") == 20, tb.get("error") or f"{tb.get('running')} running, {tb.get('via_ui_proxy_200')}/20 OK", "2, 20/20")
    df = d.get("differential")
    if df: add("Differential", "answers that differ from the majority of builds", None, f"{df.get('disagrees_with_majority')} of {df.get('compared')}", "review", False)
    return v
def report(runs):
    rows = []
    for r in runs: static(r)   # fresh static checks (another subcommand may have saved an older copy meanwhile)
    for r in runs:
        d = load(r); v = verdicts(d); fails = [x for x in v if x[5] and x[2] is False]
        ready = not fails and d.get("stack") and d.get("static")
        md = [f"# Release gate: {r}", "", f"**{'READY' if ready else 'NOT READY'}** for production" + ("" if ready else f": {len(fails)} mandatory checks fail"), "",
              "| Area | Check | Result | Needed | Pass |", "|---|---|---|---|---|"]
        for a, c, ok, val, need, mand in v:
            md.append(f"| {a} | {c} | {val} | {need} | {'yes' if ok else ('-' if ok is None else 'NO')}{'' if mand else ' (info)'} |")
        t = (d.get("static") or {}).get("traceability") or {}
        if t.get("ac_missing"): md += ["", "Criteria not traced: " + ", ".join(t["ac_missing"][:40])]
        if (d.get("differential") or {}).get("examples"): md += ["", "Differential examples:", *[f"- `{e}`" for e in d["differential"]["examples"]]]
        (OUT / f"{r}.md").write_text("\n".join(md) + "\n")
        rows.append((r, ready, len(fails), [f"{x[1]}" for x in fails]))
    sc = ["# Release gate scorecard", "", f"{dt.datetime.now(dt.timezone.utc):%F %H:%M} UTC. Per-build detail in gate/<run>.md.", "",
          "| Build | Verdict | Mandatory checks failing |", "|---|---|---|"]
    for r, ready, n, f in rows: sc.append(f"| {r} | {'READY' if ready else 'NOT READY'} | {n}: {', '.join(f)} |")
    (OUT / "SCORECARD.md").write_text("\n".join(sc) + "\n"); print("\n".join(sc))

if __name__ == "__main__":
    cmd, runs = sys.argv[1], sys.argv[2:]
    if cmd == "diff": diff(runs)
    elif cmd == "report": report(runs)
    else:
        for r in runs: {"static": static, "mutation": mutation, "stack": stack}[cmd](r)
