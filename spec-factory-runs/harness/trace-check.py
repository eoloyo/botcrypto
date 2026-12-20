#!/usr/bin/env python3
"""Traceability check for a spec-factory build, run by tool after every judged build (user, 19 Dec: "we need to force
this check each time and confirm check it").

For every story, acceptance criterion and live decision of the spec it checks that the build's TRACEABILITY.md names it,
and it CONFIRMS the pointers: each file, class, Class.method, function or test named on the lines that mention the item
must exist in the build's work tree. An item counts as confirmed only when at least one of its pointers resolves.

  trace-check.py RUN [RUN...]        writes <run dir>/judge-trace.json and prints one summary line per run
  trace-check.py --dir WORK --input INPUT [--out FILE]   for any checkout (a writer agent can run it on its own build)

Verdict (mandatory in the release gate): every story traced, >= 95% of decisions confirmed, broken pointers <= 2%.
"""
import json, os, re, subprocess, sys
from pathlib import Path

RUNS = Path("/root/src/spec-factory-runs")
SKIP = {"node_modules", "target", ".git", "dist", "build", ".m2", ".npm", "coverage", "playwright-report", "test-results"}
SRC_EXT = {".java", ".ts", ".tsx", ".js", ".mjs", ".vue", ".kt", ".py", ".sh", ".feature"}
CAMEL = r"[A-Z][a-z0-9]+(?:[A-Z][A-Za-z0-9]*)+"
CODEY = r"(Test|Tests|IT|Spec|Controller|Service|Store|Validator|Handler|Config|Configuration|Filter|Repository|Mapper|Client|Parser|View|Component|Exception|Resource|Problem|Writer|Reader|Breaker|Checker|Factory|Dto|Request|Response|Rules?)$"

def files_of(W):
    out = []
    for p in W.rglob("*"):
        rel = p.relative_to(W).parts
        if any(x in SKIP for x in rel[:-1]) or not p.is_file(): continue
        out.append(p)
    return out

class Tree:
    def __init__(self, W, INPUT=None):
        self.input = INPUT; self.input_names = {p.name for p in INPUT.rglob("*")} if INPUT else set()
        self.W = W; self.files = files_of(W)
        self.rel = [str(p.relative_to(W)) for p in self.files]
        self.stems = {}
        for p in self.files:
            if p.suffix in SRC_EXT: self.stems.setdefault(p.stem.split(".")[0], []).append(p)
        self.names = {p.name for p in self.files}
        self._text = {}
        self.dirs = {str(p.relative_to(W)) for p in W.rglob("*") if p.is_dir() and not set(p.relative_to(W).parts) & SKIP}
        self.src_blob = "\n".join(self.text(p) for p in self.files if p.suffix in SRC_EXT and p.stat().st_size < 2_000_000)
    def text(self, p):
        if p not in self._text: self._text[p] = p.read_text(errors="ignore")
        return self._text[p]
    def files_for(self, t):
        t = t.strip().strip("`'\"()[],;:").replace("…/", "").replace(".../", "").lstrip("./"); t = re.sub(r"\(\)$", "", t)
        segs = [x for x in t.split("/") if x]; last = segs[-1] if segs else t
        m = None if re.search(r"\.(java|kt|tsx?|jsx?|mjs|vue|py|sh)$", last) else re.match(rf"^({CAMEL}|[A-Z][a-z0-9]+)(?:[.#]([a-zA-Z_]\w*))?$", last)
        if m: return "symbol", self.stems.get(m.group(1)) or [], m.group(2)
        if re.match(r"^[a-z_]\w*[A-Z]\w*$", t): return "function", [f for f in self.files if f.suffix in SRC_EXT and re.search(rf"\b{re.escape(t)}\b", self.text(f))], t
        g = t.rstrip("/*").rstrip("/")
        fs = [p for p, r in zip(self.files, self.rel) if r == g or r.endswith("/" + g) or r.startswith(g + "/") or re.search(rf"(^|/){re.escape(g)}\.\w+$", r)]
        return "path", fs, None
    def evidence(self, tok):
        """"ok", "stub" (exists but holds no real logic) or None (cannot tell: a library class, an input file)."""
        kind, fs, meth = self.files_for(tok)
        if not fs: return None
        if kind in ("symbol", "function") and meth:
            seen = [substantive_method(self.text(f), meth) for f in fs]
            if True in seen: return "ok"
            if False in seen: return "stub"
        for f in fs:
            cl = code_lines(self.text(f)) if f.stat().st_size < 2_000_000 else ["x"] * 10
            need = 3 if f.suffix in SRC_EXT or f.suffix in (".sh", "") else 1
            if len(cl) >= need and not (STUB.search(self.text(f)) and len(cl) <= 8): return "ok"
        return "stub"
    def test_ok(self, tok, results):
        """A real test (annotation and assertions in its file) that passed in a test run of this build."""
        kind, fs, meth = self.files_for(tok)
        fs = [f for f in fs if REAL_TEST.search(self.text(f)) and ASSERTS.search(self.text(f))]
        if not fs: return False
        for f in fs:
            for key in {f.stem, f.name, f.stem.split(".")[0]}:
                e = results.get(key)
                if not e: continue
                if meth: 
                    if meth in e["passed"] and meth not in e["failed"]: return True
                elif e["passed"] and not e["failed"]: return True
        return False
    def resolve(self, tok):
        """True/False if tok is a checkable pointer, None if it is not a pointer (an endpoint, a phrase)."""
        t = tok.strip().strip("`'\"()[],;:").replace("…/", "").replace(".../", "").lstrip("./")
        t = re.sub(r"\(\)$", "", t)
        if not t or re.match(r"^(GET|POST|PUT|PATCH|DELETE|HEAD|OPTIONS)\b", t) or t.startswith("/") or " " in t: return None
        if re.search(r"https?:", t): return None
        if "{" in t or t.lower() in ("n/a", "na", "tbd"): return None
        if re.match(r"^(application|text|image|multipart)/", t): return None          # a media type
        if re.search(r"(^|/)target/", t): return None                                    # generated at build time
        if re.match(r"^(\.\./)*input/", t) or t in self.input_names: return True if self.input and (self.input / re.sub(r"^(\.\./)*input/", "", t)).exists() or t in self.input_names else False
        segs = [x for x in re.split(r"[/]", t) if x]
        # "D100/D159", "401/403", "LIMIT/OFFSET", "SIMPL-18162/AC4", "82/66": references or words, not a path
        if "/" in t and all(re.match(r"^([DEQ]\d+|\d+%?|[A-Z][A-Z0-9_-]*|SIMPL-\d+|AC\d+)$", x) for x in segs): return None
        last = segs[-1] if segs else t
        if "/" in t and re.match(rf"^{CAMEL}[.#][a-z]\w*$", last): t = last     # …/store/VocabularyStore.listVocabularies
        if "*" in t:
            import fnmatch; g = t.rstrip("/")
            return any(fnmatch.fnmatch(r, g) or fnmatch.fnmatch(r, "*/" + g) for r in self.rel)
        if "/" in t or re.search(r"\.(java|ts|tsx|js|vue|md|ya?ml|sh|ttl|json|conf|feature|properties|xml)$", t):
            g = t.rstrip("/*").rstrip("/")
            if g in self.dirs or any(r == g or r.endswith("/" + g) or r.startswith(g + "/") for r in self.rel): return True
            if any(d.endswith("/" + g) for d in self.dirs): return True
            base = g.split("/")[-1]
            if "." in base and base in self.names and "/" not in g: return True
            # a source path without its extension: validation/SemanticRules
            return any(re.search(rf"(^|/){re.escape(g)}\.\w+$", r) for r in self.rel)
        m = re.match(rf"^({CAMEL}|[A-Z][a-z0-9]+)(?:[.#]([a-zA-Z_]\w*))?$", t)
        if m:
            cls, meth = m.group(1), m.group(2)
            fs = self.stems.get(cls)
            if not fs:  # inner class, or a library class the code uses (Jena's ParameterizedSparqlString)
                if re.search(rf"\b{cls}\b", self.src_blob):
                    return True if not meth else bool(re.search(rf"\b{meth}\b", self.src_blob))
                # an unknown capitalised word ("OpenAPI", "W3C", "This") is prose; a code-like name that is absent is broken
                return False if re.search(CODEY, cls) else None
            return True if not meth else any(re.search(rf"\b{re.escape(meth)}\b", self.text(f)) for f in fs)
        if re.match(r"^[a-z_]\w*[A-Z]\w*$", t) or re.match(r"^[a-z]\w+\.[a-z]\w+$", t):   # camelCase function, or obj.method
            return all(re.search(rf"\b{re.escape(x)}\b", self.src_blob) for x in t.split("."))
        return None

def pointers(line):
    toks = re.findall(r"`([^`]+)`", line)
    bare = re.sub(r"`[^`]*`", " ", line)
    toks += re.findall(r"(?<![\w/.-])((?:[\w.-]+/)+[\w.*-]*|[\w-]+\.(?:java|ts|vue|ya?ml|sh|md|ttl|json|feature))(?![\w/])", bare)
    toks += re.findall(rf"\b({CAMEL}(?:[.#][a-z]\w*)?)\b", bare)
    out = []
    for t in toks:  # a backtick may hold several names: `ApiController` `getVocabularies` or "A, B"
        out += [x for x in re.split(r"[,\s]+", t) if x] if not re.match(r"^(GET|POST|PUT|PATCH|DELETE)\b", t) else [t]
    return out

# ---------------------------------------------------------------- evidence (user, 19 Dec: "make sure real code or
# scripts facts do really exist"): a pointer counts only when what it names is substantive, and a test only when it is
# a real test that passed in a test run of this build.
STUB = re.compile(r"TODO|FIXME|not (yet )?implemented|UnsupportedOperationException|NotImplementedError|placeholder", re.I)
REAL_TEST = re.compile(r"@Test\b|@ParameterizedTest\b|@RepeatedTest\b|\bit\s*\(|\btest\s*\(|\bdescribe\s*\(")
ASSERTS = re.compile(r"\bassert|\bexpect\s*\(|\bverify\s*\(|\bassertThat\b|\.should\b|\bfail\s*\(")
M2 = "/root/.cache/ollama-agent/home/.m2/repository"

def code_lines(text):
    out = []
    for l in text.splitlines():
        s = l.strip()
        if not s or s.startswith(("//", "#", "*", "/*", "<!--", "--")): continue
        out.append(s)
    return out

def body_after(text, start):
    """The text between the first { at or after start and its matching }."""
    i = text.find("{", start)
    if i < 0: return None
    depth = 0
    for j in range(i, min(len(text), i + 200_000)):
        c = text[j]
        if c == "{": depth += 1
        elif c == "}":
            depth -= 1
            if depth == 0: return text[i + 1:j]
    return None

def substantive_method(text, meth):
    empty = False
    for m in re.finditer(rf"\b{re.escape(meth)}\s*(\(|=\s*(async\s*)?\(|:\s*(async\s*)?function)", text):
        # a declaration: its parameter list closes and a body opens before any ';' (a call site has a ';' first)
        close = text.find(")", m.end()); brace = text.find("{", m.end()); semi = text.find(";", m.end())
        if brace < 0 or close < 0 or (0 <= semi < brace): continue
        b = body_after(text, m.end())
        if b is None: continue
        cl = code_lines(b)
        if not cl: empty = True; continue
        if STUB.search(b) and len(cl) <= 3: return False
        return True
    return False if empty else None   # no body found (abstract, interface, a call site only): leave it to the class

def run_tests(W, out_dir):
    """Run the build's own tests: backend `mvn test` (offline, unit tests) and the UI's vitest/jest with a JUnit report."""
    import shutil
    W = Path(W); out_dir = Path(out_dir); shutil.rmtree(out_dir, ignore_errors=True); out_dir.mkdir(parents=True, exist_ok=True); log = []
    mvn = shutil.which("mvn") or "/opt/maven/bin/mvn"; npx = shutil.which("npx") or "/opt/node22/bin/npx"
    for p in list(W.rglob("surefire-reports")) + list(W.rglob("failsafe-reports")):   # no stale reports from earlier runs
        if "node_modules" not in p.parts: shutil.rmtree(p, ignore_errors=True)
    for pom in [W / "backend/pom.xml", W / "pom.xml"] + sorted(W.glob("*/pom.xml")):
        if pom.exists():
            r = subprocess.run([mvn, "-B", "-q", "-o", f"-Dmaven.repo.local={M2}", "-Dmaven.test.failure.ignore=true", "-DskipITs",
                                "-Djacoco.skip=true", "-Dspotless.check.skip=true", "-Dcheckstyle.skip=true", "test"],
                               cwd=pom.parent, capture_output=True, text=True, timeout=1800)
            log.append(f"mvn test in {pom.parent.relative_to(W)}: exit {r.returncode}")
            if r.returncode:   # keep the reason: a failed run silently lowers the tested share
                (out_dir / "mvn-test-failure.log").write_text((r.stdout + r.stderr)[-20000:])
                log.append("  " + " | ".join(l.strip()[:200] for l in (r.stdout + r.stderr).splitlines() if "ERROR" in l)[:600])
            break
    for pkg in [W / "ui/package.json", W / "frontend/package.json"]:
        if not pkg.exists(): continue
        t = pkg.read_text(errors="ignore"); junit = out_dir / f"ui-junit.xml"
        if "vitest" in t: cmd = [npx, "--no-install", "vitest", "run", "--reporter=junit", f"--outputFile={junit}"]
        elif "jest" in t: cmd = [npx, "--no-install", "jest", "--ci", "--reporters=jest-junit"]
        else: continue
        env = {**os.environ, "JEST_JUNIT_OUTPUT_FILE": str(junit), "CI": "1"}
        r = subprocess.run(cmd, cwd=pkg.parent, capture_output=True, text=True, timeout=1200, env=env)
        log.append(f"{cmd[2]} in {pkg.parent.relative_to(W)}: exit {r.returncode}"); break
    return log

def test_results(W, extra_dirs=()):
    """{simple class or test file name: {"passed": set(names), "failed": set(names)}} from JUnit XML reports."""
    import xml.etree.ElementTree as ET
    res = {}
    files = [p for p in Path(W).rglob("*.xml") if "node_modules" not in p.parts and
             ("surefire-reports" in p.parts or "failsafe-reports" in p.parts or "junit" in p.name.lower() or "test-results" in p.parts)]
    for d in extra_dirs: files += list(Path(d).glob("*.xml"))
    for f in files:
        try: root = ET.parse(f).getroot()
        except Exception: continue
        for tc in root.iter("testcase"):
            cls = tc.get("classname") or ""; name = (tc.get("name") or "").split("(")[0].strip()
            keys = {cls.split(".")[-1], Path(cls).name, Path(cls).name.split(".")[0], Path(tc.get("file") or "").name} - {""}
            bad = tc.find("failure") is not None or tc.find("error") is not None
            skipped = tc.find("skipped") is not None
            for k in keys:
                e = res.setdefault(k, {"passed": set(), "failed": set()})
                if bad: e["failed"].add(name)
                elif not skipped: e["passed"].add(name)
    return res

def is_test(tok): return bool(re.search(r"(Test|Tests|IT|Spec)\b|\.(test|spec)\.[jt]s", tok))

def check(W, INPUT):
    W, INPUT = Path(W), Path(INPUT)
    tr = next((p for p in (W / "TRACEABILITY.md", W / "docs/TRACEABILITY.md") if p.exists()), None)
    stories = sorted((INPUT / "specs/stories").glob("SIMPL-*.md"))
    acs = {st.stem: sorted(set(re.findall(r"\bAC\s?(\d+)\b", st.read_text())), key=int) for st in stories}
    dec = json.loads((INPUT / "decisions/decisions.json").read_text())
    dids = [x["id"] for x in dec if not x.get("overridden_by") and not re.search(r"withdrawn", x.get("decision", ""), re.I)]
    r = {"file": str(tr.relative_to(W)) if tr else None, "stories": len(acs), "decisions": len(dids)}
    if not tr:
        r.update(verdict=False, reason="no TRACEABILITY.md"); return r
    T = Tree(W, INPUT)
    r["tests_run"] = run_tests(W, OUTDIR) if RUN_TESTS else []
    results = test_results(W, [OUTDIR] if RUN_TESTS else [])
    r["test_results"] = {"classes_or_files": len(results), "passed": sum(len(v["passed"]) for v in results.values()),
                         "failed": sum(len(v["failed"]) for v in results.values())}
    txt = tr.read_text(errors="ignore"); lines = txt.splitlines()
    others = "\n".join(T.text(p) for p in T.files if p.suffix == ".md" and p != tr and "input" not in p.relative_to(W).parts[:1])
    def lines_for(i): return [l for l in lines if re.search(rf"(?<![\w-]){re.escape(i)}(?![\w-])", l)]
    def section(i):
        parts = re.split(rf"(?m)^#+.*(?<![\w-]){re.escape(i)}(?![\w-]).*$", txt)
        return re.split(r"(?m)^#+ ", parts[1])[0].splitlines() if len(parts) > 1 else []
    broken_all, checked_all = [], 0
    stub_all = []
    def judge_item(i):
        nonlocal checked_all
        ls = lines_for(i) + section(i)
        if not ls:   # not in the trace file: a citation in source code is a trace too (the file citing it is the pointer)
            pat = rf"(?<![\w-]){re.escape(i)}(?![\w-])"
            src = [f for f in T.files if f.suffix in SRC_EXT and f.stat().st_size < 2_000_000 and re.search(pat, T.text(f))]
            if src:
                tests = [f for f in src if is_test(f.name) or "test" in f.parts]
                tested = any(T.test_ok(f.name, results) for f in tests)
                real = any(T.evidence(str(f.relative_to(W))) == "ok" for f in src)
                return {"status": "confirmed" if real else "stub", "in_code": True, "with_test": tested,
                        "links": [[str(f.relative_to(W)), None] for f in src if f not in tests and T.evidence(str(f.relative_to(W))) == "ok"]}
            return {"status": "missing_elsewhere" if re.search(pat, others) else "missing"}
        ok, bad, stubs, test, links = [], [], [], False, []
        for l in ls:
            for p in pointers(l):
                v = T.resolve(p)
                if v is None: continue
                checked_all += 1
                if not v: bad.append(p); continue
                e = T.evidence(p)
                if e == "stub": stubs.append(p); continue
                ok.append(p)
                if not is_test(p):   # the code the decision points at (for mutation testing of each decision's code)
                    kind, fs, meth = T.files_for(p)
                    if kind == "path" and len(fs) > 3: fs = []   # a whole folder is not this decision's code
                    links += [[str(f.relative_to(W)), meth] for f in fs if not (is_test(f.name) or "test" in f.relative_to(W).parts)]
                if is_test(p) and T.test_ok(p, results): test = True
        if not test:   # a real test that passed and names the decision in its own code also backs it
            pat = rf"(?<![\w-]){re.escape(i)}(?![\w-])"
            test = any(T.test_ok(f.name, results) for f in T.files
                       if f.suffix in SRC_EXT and (is_test(f.name) or "test" in f.parts) and re.search(pat, T.text(f)))
        bad = sorted(set(bad)); broken_all.extend((i, b) for b in bad)
        stubs = sorted(set(stubs)); stub_all.extend((i, b) for b in stubs)
        st = "confirmed" if ok else ("stub" if stubs else ("broken" if bad else "unpointed"))
        return {"status": st, "with_test": test, "links": [list(x) for x in sorted({tuple(x) for x in links}, key=str)], **({"broken": bad} if bad else {}), **({"stubs": stubs} if stubs else {})}
    dres = {i: judge_item(i) for i in dids}
    sres = {s: judge_item(s) for s in acs}
    def count(res, st): return sorted(k for k, v in res.items() if v["status"] == st)
    r["stories_by_status"] = {st: count(sres, st) for st in ("confirmed", "stub", "unpointed", "broken", "missing_elsewhere", "missing")}
    r["decisions_by_status"] = {st: count(dres, st) for st in ("confirmed", "stub", "unpointed", "broken", "missing_elsewhere", "missing")}
    r["decisions_confirmed"] = len(r["decisions_by_status"]["confirmed"])
    r["decisions_confirmed_in_code_only"] = sum(1 for v in dres.values() if v.get("in_code"))
    r["decisions_confirmed_with_test"] = sum(1 for v in dres.values() if v["status"] == "confirmed" and v["with_test"])
    r["pointers_checked"] = checked_all; r["pointers_broken"] = len(set(b for _, b in broken_all))
    r["broken_pointers"] = sorted({f"{i}: {b}" for i, b in broken_all})[:60]
    untraced_st = [s for s, v in sres.items() if v["status"] in ("missing", "missing_elsewhere")]
    r["stories_untraced"] = untraced_st
    pct = 100 * r["decisions_confirmed"] / max(1, len(dids)); r["decisions_confirmed_pct"] = round(pct, 1)
    bpct = 100 * r["pointers_broken"] / max(1, checked_all); r["pointers_broken_pct"] = round(bpct, 1)
    r["decisions_untested"] = sorted(k for k, v in dres.items() if not v.get("with_test"))
    r["stub_pointers"] = sorted({f"{i}: {b}" for i, b in stub_all})[:60]
    r["pointers_stub"] = len(set(b for _, b in stub_all))
    bpct = 100 * (r["pointers_broken"] + r["pointers_stub"]) / max(1, checked_all); r["pointers_broken_pct"] = round(bpct, 1)
    tpct = 100 * r["decisions_confirmed_with_test"] / max(1, len(dids)); r["decisions_tested_pct"] = round(tpct, 1)
    r["decision_links"] = {k: v.get("links", []) for k, v in dres.items() if v.get("links")}
    r["verdict"] = not untraced_st and pct >= 95 and tpct >= 80 and bpct <= 2
    r["needs"] = ("every story traced; >= 95% of decisions confirmed by an existing, substantive file, class, method or script "
                  "(not a stub); >= 80% of decisions backed by a real test (annotation and assertions) that passed in a test run "
                  "of this build; <= 2% broken or stub pointers")
    return r

def line(run, r):
    if not r.get("file"): return f"{run}: no TRACEABILITY.md -> FAIL"
    d = r["decisions_by_status"]
    return (f"{run}: decisions confirmed {r['decisions_confirmed']}/{r['decisions']} ({r['decisions_confirmed_pct']}%, {r['decisions_confirmed_in_code_only']} by code citation, "
            f"{r['decisions_confirmed_with_test']} with a passing test = {r.get('decisions_tested_pct')}%), stub {len(d.get('stub', []))}, mention only {len(d['unpointed'])}, broken {len(d['broken'])}, "
            f"elsewhere only {len(d['missing_elsewhere'])}, missing {len(d['missing'])}; stories untraced {len(r['stories_untraced'])}; "
            f"pointers broken {r['pointers_broken']} + stub {r.get('pointers_stub', 0)} of {r['pointers_checked']}; tests passed {r.get('test_results', {}).get('passed')} failed {r.get('test_results', {}).get('failed')} -> {'PASS' if r['verdict'] else 'FAIL'}")

RUN_TESTS = False; OUTDIR = Path("/tmp/trace-check-tests")
if __name__ == "__main__":
    a = sys.argv[1:]
    if "--run-tests" in a: RUN_TESTS = True; a.remove("--run-tests")
    if a and a[0] == "--dir":
        W = a[1]; OUTDIR = Path("/tmp/trace-check-tests") / Path(W).resolve().parent.parent.name; I = a[a.index("--input") + 1]; r = check(W, I)
        if "--out" in a: Path(a[a.index("--out") + 1]).write_text(json.dumps(r, indent=1))
        print(line(Path(W).name, r))
        if r.get("file"):
            d = r["decisions_by_status"]
            for k, what in (("missing", "decisions named nowhere"), ("missing_elsewhere", "decisions only in other documents (not a trace: add them to TRACEABILITY.md with the code and test)"),
                            ("unpointed", "decisions in TRACEABILITY.md without an existing file, class, method or test next to them"),
                            ("broken", "decisions whose pointers all fail")):
                if d[k]: print(f"- {what}: {', '.join(d[k])}")
            if r["stories_untraced"]: print(f"- stories not traced: {', '.join(r['stories_untraced'])}")
            if r["broken_pointers"]: print("- broken pointers (item: name that does not exist): " + "; ".join(r["broken_pointers"]))
            if r.get("stub_pointers"): print("- stub pointers (item: name that exists but holds no real logic): " + "; ".join(r["stub_pointers"]))
            nt = [k for k in r.get("decisions_by_status", {}).get("confirmed", []) if k in r.get("_untested", [])]
            if r.get("decisions_untested"): print(f"- decisions without a real, passing test ({len(r['decisions_untested'])}): " + ", ".join(r["decisions_untested"]))
            if r.get("tests_run"): print("- test run: " + "; ".join(r["tests_run"]))
        sys.exit(0 if r.get("verdict") else 1)
    for run in a:
        R = RUNS / f"simpl-open-vocabulary-manager-{run}"
        OUTDIR = Path(f"/tmp/trace-check-tests/{run}")
        try:
            r = check(R / "build/work", R / "build/input"); (R / "judge-trace.json").write_text(json.dumps(r, indent=1, ensure_ascii=False))
            print(line(run, r))
        except Exception as e: print(f"{run}: error {e}")
