#!/usr/bin/env python3
"""Mutation testing of each decision's linked code (user, 19 Dec: "yes add mutation testing to the judge and gate").

decision-mutation.py RUN...      runs PIT on the build's backend (time-boxed), then scores each decision on the mutants
                                 inside the code its trace points at (judge-trace.json "decision_links"; trace-check runs
                                 first if missing). Writes <run dir>/judge-mutation.json.
decision-mutation.py --rescore RUN...   rescore from the saved mutants (no PIT run).

A decision is "mutation-backed" when the build's own tests kill >= 60% of the mutants in its linked code.
Decisions whose linked code has no mutants (configuration, documents, front-end TypeScript, scripts) are reported as
"not mutable" and do not count either way. Bar: >= 80% of mutable decisions mutation-backed, and >= 60% of all
mutants in decision-linked code killed.
"""
import json, os, re, shutil, subprocess, sys, time
from pathlib import Path

RUNS = Path("/root/src/spec-factory-runs")
M2 = "/root/.cache/ollama-agent/home/.m2/repository"
WORK = Path("/tmp/decision-mutation")
KILLED = ("KILLED", "TIMED_OUT", "MEMORY_ERROR")
PER_DECISION_BAR, SHARE_BAR, POOLED_BAR = 60, 80, 60
PIT = """<plugin><groupId>org.pitest</groupId><artifactId>pitest-maven</artifactId><version>1.17.4</version>
<dependencies><dependency><groupId>org.pitest</groupId><artifactId>pitest-junit5-plugin</artifactId><version>1.2.1</version></dependency></dependencies>
<configuration><timestampedReports>false</timestampedReports><outputFormats><param>XML</param></outputFormats><threads>2</threads>
<excludedTestClasses><param>*IT</param><param>*IntegrationTest</param><param>*Testcontainers*</param><param>*ApplicationTests</param><param>*E2E*</param></excludedTestClasses>
<timeoutConstant>8000</timeoutConstant><failWhenNoMutations>false</failWhenNoMutations></configuration></plugin>"""

def log(m): print(f"{time.strftime('%Y-%m-%d %H:%M:%S', time.gmtime())} UTC {m}", flush=True)

def run_pit(W, top, timeout=3000):
    """PIT over the backend's own unit tests. Returns (summary, mutants) where mutants are dicts."""
    pom = next((p for p in [W / "backend/pom.xml", W / "pom.xml"] + sorted(W.glob("*/pom.xml")) if p.exists()), None)
    if not pom: return {"error": "no pom.xml"}, []
    shutil.rmtree(top, ignore_errors=True)
    # the whole work tree: some tests read the build's docs (SHACL shapes, the contract) by relative path
    shutil.copytree(W, top, ignore=shutil.ignore_patterns("target", "node_modules", ".git", "dist", "*.tar", "*.tgz"))
    tmp = top / pom.parent.relative_to(W); p = tmp / "pom.xml"; t = p.read_text()
    if "<plugins>" in t: t = t.replace("<plugins>", "<plugins>" + PIT, 1)
    else: t = t.replace("</build>", f"<plugins>{PIT}</plugins></build>", 1) if "</build>" in t else t.replace("</project>", f"<build><plugins>{PIT}</plugins></build></project>")
    dep = "<dependency><groupId>org.junit.platform</groupId><artifactId>junit-platform-launcher</artifactId><scope>test</scope></dependency>"
    dm = re.search(r"<dependencyManagement>.*?</dependencyManagement>", t, re.S); i = t.find("<dependencies>", dm.end() if dm else 0)
    if "junit-platform-launcher" not in t and i != -1: t = t[:i] + "<dependencies>" + dep + t[i + len("<dependencies>"):]
    p.write_text(t); t0 = time.time()
    try:
        pr = subprocess.run(["mvn", "-q", "-B", f"-Dmaven.repo.local={M2}", "-DskipITs", "-Dsurefire.failIfNoSpecifiedTests=false",
                             "test-compile", "org.pitest:pitest-maven:mutationCoverage"], cwd=tmp, capture_output=True, text=True, timeout=timeout)
        rc, out = pr.returncode, pr.stdout + pr.stderr
    except subprocess.TimeoutExpired: rc, out = "timeout", f"PIT stopped after {timeout} s"
    s = {"seconds": round(time.time() - t0), "rc": rc}
    xml = tmp / "target/pit-reports/mutations.xml"
    if not xml.exists(): s["error"] = out[-1500:]; return s, []
    ms = []
    for blk in re.findall(r"<mutation\b(.*?)</mutation>", xml.read_text(), re.S):
        st = re.search(r"status=['\"](\w+)['\"]", blk)
        g = lambda tag: (re.search(rf"<{tag}>(.*?)</{tag}>", blk, re.S) or [None, ""])[1]
        ms.append({"status": st.group(1) if st else "?", "file": g("sourceFile"), "cls": g("mutatedClass"),
                   "method": g("mutatedMethod"), "line": g("lineNumber")})
    killed = sum(m["status"] in KILLED for m in ms); cov = sum(m["status"] != "NO_COVERAGE" for m in ms)
    s.update({"mutants": len(ms), "killed": killed, "no_coverage": len(ms) - cov,
              "score_pct": round(100 * killed / len(ms), 1) if ms else None, "test_strength_pct": round(100 * killed / cov, 1) if cov else None})
    return s, ms

def fqn(W, rel):
    """backend/src/main/java/eu/x/Foo.java -> eu.x.Foo (from its package line); None for non-JVM files."""
    f = W / rel
    if f.suffix not in (".java", ".kt") or not f.exists(): return None
    m = re.search(r"^\s*package\s+([\w.]+)", f.read_text(errors="ignore"), re.M)
    return f"{m.group(1)}.{f.stem}" if m else f.stem

def score(W, links, ms):
    by_cls = {}
    for i, m in enumerate(ms): by_cls.setdefault(m["cls"].split("$")[0], []).append(i)
    res = {}
    for d, ls in links.items():
        hit = set()
        for rel, meth in ls:
            c = fqn(W, rel)
            if not c: continue
            for i in by_cls.get(c, []):
                mm = ms[i]["method"]
                if not meth or mm == meth or re.match(rf"lambda\${re.escape(meth)}\$", mm): hit.add(i)
        if not hit: continue
        k = sum(ms[i]["status"] in KILLED for i in hit)
        res[d] = {"mutants": len(hit), "killed": k, "no_coverage": sum(ms[i]["status"] == "NO_COVERAGE" for i in hit),
                  "score_pct": round(100 * k / len(hit), 1)}
    return res

def evaluate(run, W, tr, s, ms):
    links = tr.get("decision_links") or {}
    per = score(W, links, ms)
    backed = sorted(d for d, v in per.items() if v["score_pct"] >= PER_DECISION_BAR)
    # pooled: every mutant inside any decision's linked code, counted once
    hitall = set()
    by_cls = {}
    for i, m in enumerate(ms): by_cls.setdefault(m["cls"].split("$")[0], []).append(i)
    for d, ls in links.items():
        for rel, meth in ls:
            c = fqn(W, rel)
            for i in by_cls.get(c, []) if c else []:
                mm = ms[i]["method"]
                if not meth or mm == meth or re.match(rf"lambda\${re.escape(meth)}\$", mm): hitall.add(i)
    pk = sum(ms[i]["status"] in KILLED for i in hitall)
    pooled = round(100 * pk / len(hitall), 1) if hitall else None
    n_dec = tr.get("decisions") or 0
    share = round(100 * len(backed) / len(per), 1) if per else None
    weak = sorted(((d, v["score_pct"], v["mutants"]) for d, v in per.items() if v["score_pct"] < PER_DECISION_BAR), key=lambda x: x[1])
    r = {"pit": s, "decisions": n_dec, "decisions_with_links": len(links), "decisions_mutable": len(per),
         "decisions_not_mutable": n_dec - len(per), "decisions_mutation_backed": len(backed),
         "decisions_backed_pct": share, "decision_code_mutants": len(hitall), "decision_code_killed": pk,
         "decision_code_score_pct": pooled, "weak_decisions": [f"{d}: {p}% of {n}" for d, p, n in weak][:80],
         "per_decision": per,
         "verdict": bool(per) and share >= SHARE_BAR and (pooled or 0) >= POOLED_BAR,
         "needs": f">= {SHARE_BAR}% of mutable decisions with >= {PER_DECISION_BAR}% of the mutants in their linked code killed by the build's own tests, "
                  f"and >= {POOLED_BAR}% of all mutants in decision-linked code killed"}
    if s.get("error"): r["verdict"] = False
    return r

def line(run, r):
    p = r["pit"]
    if p.get("error"): return f"{run}: PIT failed ({p['error'][-160:].strip()}) -> FAIL"
    return (f"{run}: PIT {p.get('killed')}/{p.get('mutants')} killed ({p.get('score_pct')}%) in {p.get('seconds')} s; decisions mutable {r['decisions_mutable']}/{r['decisions']}, "
            f"mutation-backed {r['decisions_mutation_backed']} ({r['decisions_backed_pct']}%); decision-linked code {r['decision_code_killed']}/{r['decision_code_mutants']} "
            f"({r['decision_code_score_pct']}%) -> {'PASS' if r['verdict'] else 'FAIL'}")

def writer(a):
    """Writer mode (in the writer's definition of done): --dir WORK --input INPUT. Exit 1 on FAIL, with the weak decisions."""
    import importlib.util
    W = Path(a[a.index("--dir") + 1]).resolve(); I = Path(a[a.index("--input") + 1]).resolve()
    sp = importlib.util.spec_from_file_location("tc", "/root/bin/trace-check.py"); tc = importlib.util.module_from_spec(sp); sp.loader.exec_module(tc)
    tr = tc.check(W, I)
    if not tr.get("decision_links"): print("no decision is traced to code yet: run trace-check.py first -> FAIL"); return 1
    s, ms = run_pit(W, WORK / ("writer-" + W.parent.parent.name)); shutil.rmtree(WORK / ("writer-" + W.parent.parent.name), ignore_errors=True)
    r = evaluate(W.name, W, tr, s, ms); print(line(W.parent.parent.name, r))
    if r["weak_decisions"]:
        print("- decisions whose tests miss most of the bugs put in their code (decision: share caught, of N bugs): " + "; ".join(r["weak_decisions"]))
        print("  Strengthen the tests of these decisions: assert the exact results, status codes and error bodies the decision "
              "requires, including edge cases, so a small change in that code makes a test fail.")
    if s.get("error"): print("- PIT output: " + s["error"][-800:])
    return 0 if r["verdict"] else 1

def main(a):
    if "--dir" in a: sys.exit(writer(a))
    rescore = "--rescore" in a; a = [x for x in a if x != "--rescore"]
    for run in a:
        R = RUNS / f"simpl-open-vocabulary-manager-{run}"
        try:
            tp = R / "judge-trace.json"
            if not tp.exists() or "decision_links" not in json.loads(tp.read_text()):
                subprocess.run(["python3", "/root/bin/trace-check.py", "--run-tests", run], timeout=3600)
            tr = json.loads(tp.read_text())
            mp = R / "judge-mutants.json"
            if rescore and mp.exists(): d = json.loads(mp.read_text()); s, ms = d["pit"], d["mutants"]
            else:
                log(f"{run}: PIT started"); s, ms = run_pit(R / "build/work", WORK / run)
                shutil.rmtree(WORK / run, ignore_errors=True)
                mp.write_text(json.dumps({"pit": s, "mutants": ms}))
            r = evaluate(run, R / "build/work", tr, s, ms); (R / "judge-mutation.json").write_text(json.dumps(r, indent=1))
            print(line(run, r), flush=True)
        except Exception as e: print(f"{run}: error {e}", flush=True)

if __name__ == "__main__": main(sys.argv[1:])
