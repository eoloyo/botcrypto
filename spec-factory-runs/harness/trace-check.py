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
import json, re, sys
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
    T = Tree(W, INPUT); txt = tr.read_text(errors="ignore"); lines = txt.splitlines()
    others = "\n".join(T.text(p) for p in T.files if p.suffix == ".md" and p != tr and "input" not in p.relative_to(W).parts[:1])
    def lines_for(i): return [l for l in lines if re.search(rf"(?<![\w-]){re.escape(i)}(?![\w-])", l)]
    def section(i):
        parts = re.split(rf"(?m)^#+.*(?<![\w-]){re.escape(i)}(?![\w-]).*$", txt)
        return re.split(r"(?m)^#+ ", parts[1])[0].splitlines() if len(parts) > 1 else []
    broken_all, checked_all = [], 0
    def judge_item(i):
        nonlocal checked_all
        ls = lines_for(i) + section(i)
        if not ls:   # not in the trace file: a citation in source code is a trace too (the file citing it is the pointer)
            pat = rf"(?<![\w-]){re.escape(i)}(?![\w-])"
            src = [f for f in T.files if f.suffix in SRC_EXT and f.stat().st_size < 2_000_000 and re.search(pat, T.text(f))]
            if src:
                return {"status": "confirmed", "in_code": True, "with_test": any(is_test(f.name) or "test" in f.parts for f in src)}
            return {"status": "missing_elsewhere" if re.search(pat, others) else "missing"}
        ok, bad, test = [], [], False
        for l in ls:
            for p in pointers(l):
                v = T.resolve(p)
                if v is None: continue
                checked_all += 1
                (ok if v else bad).append(p)
                if v and is_test(p): test = True
        bad = sorted(set(bad)); broken_all.extend((i, b) for b in bad)
        st = "confirmed" if ok else ("broken" if bad else "unpointed")
        return {"status": st, "with_test": test, **({"broken": bad} if bad else {})}
    dres = {i: judge_item(i) for i in dids}
    sres = {s: judge_item(s) for s in acs}
    def count(res, st): return sorted(k for k, v in res.items() if v["status"] == st)
    r["stories_by_status"] = {st: count(sres, st) for st in ("confirmed", "unpointed", "broken", "missing_elsewhere", "missing")}
    r["decisions_by_status"] = {st: count(dres, st) for st in ("confirmed", "unpointed", "broken", "missing_elsewhere", "missing")}
    r["decisions_confirmed"] = len(r["decisions_by_status"]["confirmed"])
    r["decisions_confirmed_in_code_only"] = sum(1 for v in dres.values() if v.get("in_code"))
    r["decisions_confirmed_with_test"] = sum(1 for v in dres.values() if v["status"] == "confirmed" and v["with_test"])
    r["pointers_checked"] = checked_all; r["pointers_broken"] = len(set(b for _, b in broken_all))
    r["broken_pointers"] = sorted({f"{i}: {b}" for i, b in broken_all})[:60]
    untraced_st = [s for s, v in sres.items() if v["status"] in ("missing", "missing_elsewhere")]
    r["stories_untraced"] = untraced_st
    pct = 100 * r["decisions_confirmed"] / max(1, len(dids)); r["decisions_confirmed_pct"] = round(pct, 1)
    bpct = 100 * r["pointers_broken"] / max(1, checked_all); r["pointers_broken_pct"] = round(bpct, 1)
    r["verdict"] = not untraced_st and pct >= 95 and bpct <= 2
    r["needs"] = "every story traced; >= 95% of decisions confirmed by an existing file, class, method or test; <= 2% broken pointers"
    return r

def line(run, r):
    if not r.get("file"): return f"{run}: no TRACEABILITY.md -> FAIL"
    d = r["decisions_by_status"]
    return (f"{run}: decisions confirmed {r['decisions_confirmed']}/{r['decisions']} ({r['decisions_confirmed_pct']}%, {r['decisions_confirmed_in_code_only']} by code citation, "
            f"{r['decisions_confirmed_with_test']} with a test), mention only {len(d['unpointed'])}, broken {len(d['broken'])}, "
            f"elsewhere only {len(d['missing_elsewhere'])}, missing {len(d['missing'])}; stories untraced {len(r['stories_untraced'])}; "
            f"pointers broken {r['pointers_broken']}/{r['pointers_checked']} -> {'PASS' if r['verdict'] else 'FAIL'}")

if __name__ == "__main__":
    a = sys.argv[1:]
    if a and a[0] == "--dir":
        W = a[1]; I = a[a.index("--input") + 1]; r = check(W, I)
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
        sys.exit(0 if r.get("verdict") else 1)
    for run in a:
        R = RUNS / f"simpl-open-vocabulary-manager-{run}"
        try:
            r = check(R / "build/work", R / "build/input"); (R / "judge-trace.json").write_text(json.dumps(r, indent=1, ensure_ascii=False))
            print(line(run, r))
        except Exception as e: print(f"{run}: error {e}")
