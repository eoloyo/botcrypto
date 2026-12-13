#!/usr/bin/env python3
"""Self-verification for a spec-factory build: checks the build against observable evidence, never against what the
code writer reports about itself. The checks come from the spec's decisions (not from any judge suite):

  deployment  the stack starts; GET /health; a token from Keycloak (E1); an authorised read; the UI page; the
              store-down backend answers 503 problem+json with Retry-After (D44)
  edge rules  answers before routing (D67, D158, D166, D178): bad percent-encoding 400 without issues, encoded
              slash 400 before the token check, unknown method 405, TRACE 405 with Allow, URL too long 414,
              headers too large 431, all problem+json
  own tests   the build's own unit tests (mvn test, vitest) and its smoke.sh
  claims      sentences of the writer's final report that claim success, matched with the checks above

Usage: verify-build.py <run> [--no-stack] [--keep-up]. Writes <run>/verify.json and <run>/verify.md.
Takes the shared docker lock (the stack's ports are fixed by the spec)."""
import fcntl, http.client, json, os, re, subprocess, sys, time, urllib.parse, urllib.request
from pathlib import Path

RUNS = Path("/root/src/spec-factory-runs")
PROJECT = "vm-factory-run14"
API, UI, KC, SD = ("localhost", 8196), ("localhost", 4433), ("localhost", 8193), ("localhost", 8199)
TOKEN_PATH, CLIENT = "/realms/simpl/protocol/openid-connect/token", "vocabulary-tests"


def req(method, host, path, headers=None, body=None, timeout=20):
    """One raw HTTP request (no client-side normalisation of the path). Returns (status, headers, text) or (None, {}, error)."""
    try:
        c = http.client.HTTPConnection(*host, timeout=timeout)
        c.putrequest(method, path, skip_accept_encoding=True)
        for k, v in (headers or {}).items():
            c.putheader(k, v)
        if body is not None:
            c.putheader("Content-Length", str(len(body)))
        c.endheaders(body)
        r = c.getresponse(); text = r.read(200000).decode("utf-8", "replace")
        return r.status, {k.lower(): v for k, v in r.getheaders()}, text
    except Exception as e:
        return None, {}, f"{type(e).__name__}: {e}"


def is_problem(h): return "application/problem+json" in h.get("content-type", "")


def body_json(t):
    try: return json.loads(t)
    except Exception: return None


def token(user="ga-admin"):
    data = urllib.parse.urlencode({"grant_type": "password", "client_id": CLIENT, "username": user, "password": "Password1!"}).encode()
    s, h, t = req("POST", KC, TOKEN_PATH, {"Content-Type": "application/x-www-form-urlencoded"}, data)
    j = body_json(t) or {}
    return j.get("access_token"), s


def sh(cmd, cwd, timeout):
    try:
        r = subprocess.run(cmd, cwd=cwd, capture_output=True, text=True, timeout=timeout, shell=isinstance(cmd, str))
        return r.returncode, (r.stdout + r.stderr)[-1500:]
    except subprocess.TimeoutExpired:
        return -9, "timeout"


class Report:
    def __init__(self): self.items = []
    def add(self, group, name, ok, evidence, decision=""):
        self.items.append({"group": group, "check": name, "ok": ok, "evidence": evidence[:400], "decision": decision})
        print(f"  [{'PASS' if ok else 'FAIL' if ok is False else 'SKIP'}] {group}: {name} - {evidence[:140]}", flush=True)


def deployment(R, work, rep, start):
    if start:
        subprocess.run(f"docker compose -p {PROJECT} down -v --remove-orphans", shell=True, capture_output=True, timeout=300)
        rc, out = sh(["bash", "stack.sh", "up"], work, 1800)
        rep.add("deployment", "stack.sh up exits 0", rc == 0, f"exit {rc}: {out[-200:]}")
    s, h, t = req("GET", API, "/v1/health")
    j = body_json(t) or {}
    rep.add("deployment", "GET /v1/health answers 200 UP", s == 200 and str(j.get("status", "")).upper() in ("UP", "DEGRADED"), f"{s} {t[:120]}", "D44")
    tok, ts = token()
    rep.add("deployment", "a token for ga-admin from Keycloak", bool(tok), f"token endpoint {ts}", "E1")
    if tok:
        s, h, t = req("GET", API, "/v1/vocabularies", {"Authorization": f"Bearer {tok}", "Accept": "application/json"})
        rep.add("deployment", "authorised GET /v1/vocabularies is 200 JSON", s == 200 and body_json(t) is not None, f"{s} {h.get('content-type','')}")
        s, h, t = req("GET", API, "/v1/vocabularies")
        rep.add("deployment", "no token gives 401 problem+json", s == 401 and is_problem(h), f"{s} {h.get('content-type','')}", "D17")
    s, h, t = req("GET", UI, "/")
    rep.add("deployment", "the UI serves an HTML page", s == 200 and "<html" in t.lower(), f"{s} {h.get('content-type','')} {len(t)} bytes")
    s2, h2, t2 = req("GET", UI, "/v1/health")
    rep.add("deployment", "the UI origin reaches the API (/v1/health through the proxy)", s2 in (200, 503) and body_json(t2) is not None, f"{s2} {t2[:80]}")
    # store-down backend (D44): its own start command, then 503 with Retry-After
    rc, out = sh(["bash", "stack.sh", "store-down-up"], work, 900)
    rep.add("deployment", "stack.sh store-down-up exits 0", rc == 0, f"exit {rc}: {out[-200:]}")
    ok, ev = False, ""
    for _ in range(12):   # a backend that is not ready yet is a deployment bug too, but give it a minute
        s, h, t = req("GET", SD, "/v1/vocabularies", {"Authorization": f"Bearer {tok}"} if tok else {})
        ok = s == 503 and is_problem(h) and h.get("retry-after") == "5"; ev = f"{s} {h.get('content-type','')} Retry-After={h.get('retry-after')}"
        if s is not None: break
        time.sleep(5)
    rep.add("deployment", "store-down backend gives 503 problem+json, Retry-After 5", ok, ev, "D44")
    sh(["bash", "stack.sh", "store-down-down"], work, 300)
    return tok


def edge_rules(rep, tok):
    auth = {"Authorization": f"Bearer {tok}"} if tok else {}
    def problem_400_no_issues(s, h, t):
        j = body_json(t) or {}
        return s == 400 and is_problem(h) and "badRequest" in str(j.get("type", "")) and not j.get("issues")
    s, h, t = req("GET", API, "/v1/vocabularies?name=%zz", auth)
    rep.add("edge", "bad percent-encoding gives 400 badRequest without issues", problem_400_no_issues(s, h, t), f"{s} {h.get('content-type','')} {t[:120]}", "D158")
    s, h, t = req("GET", API, "/v1/vocabularies/a%2Fb")
    rep.add("edge", "encoded slash gives 400 problem+json before the token check", problem_400_no_issues(s, h, t), f"{s} {h.get('content-type','')} {t[:120]}", "D67")
    s, h, t = req("QUERY", API, "/v1/vocabularies", auth)
    rep.add("edge", "a method the server does not know gives 405", s == 405, f"{s} {h.get('content-type','')}", "D67")
    s, h, t = req("TRACE", API, "/v1/vocabularies", auth)
    rep.add("edge", "TRACE gives 405 problem+json with Allow", s == 405 and is_problem(h) and bool(h.get("allow")), f"{s} {h.get('content-type','')} Allow={h.get('allow')}", "D166, D178")
    s, h, t = req("GET", API, "/v1/vocabularies?name=" + "a" * 70000, auth)
    rep.add("edge", "a URL that is too long gives 414 problem+json", s == 414 and is_problem(h), f"{s} {h.get('content-type','')}", "D158, D178")
    s, h, t = req("GET", API, "/v1/vocabularies", {**auth, "X-Large": "a" * 140000})
    rep.add("edge", "headers that are too large give 431 problem+json", s == 431 and is_problem(h), f"{s} {h.get('content-type','')}", "D158, D178")


def multipart(fields, file_text, fname="v.ttl"):
    b = "----vbBoundary7d3f"; parts = []
    for k, v in fields.items():
        vals = v if isinstance(v, list) else [v]
        for x in vals:
            parts.append(f'--{b}\r\nContent-Disposition: form-data; name="{k}"\r\n\r\n{x}\r\n')
    parts.append(f'--{b}\r\nContent-Disposition: form-data; name="vocabularyFile"; filename="{fname}"\r\nContent-Type: text/turtle\r\n\r\n{file_text}\r\n--{b}--\r\n')
    return "".join(parts).encode(), f"multipart/form-data; boundary={b}"


TTL_OK = "@prefix skos: <http://www.w3.org/2004/02/skos/core#> .\n@prefix ex: <http://example.org/vb#> .\nex:c a skos:Concept ; skos:prefLabel \"C\"@en .\n"


def api_rules(rep, tok):
    """Rules of the decisions that builds most often get wrong, checked on data this check creates (E4: never on an
    empty store; names carry a run id and lists are filtered on it)."""
    import random, string
    if not tok:
        rep.add("api rules", "api rules need a token", False, "no token"); return
    auth = {"Authorization": f"Bearer {tok}", "Accept": "application/json"}
    rid = "Vb" + "".join(random.choice(string.ascii_lowercase) for _ in range(6))
    names = [f"Q{rid}Ba", f"Q{rid}AZ", f"Q{rid}Ab"]          # created in this order, one second apart
    created = []
    for n in names:
        body, ct = multipart({"name": n, "description": "verifier", "changelog": "v1"}, TTL_OK)
        s, h, t = req("POST", API, "/v1/vocabularies", {**auth, "Content-Type": ct}, body)
        created.append((n, s)); time.sleep(1.2)
    ok_create = all(s == 201 for _, s in created)
    rep.add("api rules", "three vocabularies can be created (setup for the sort checks)", ok_create, str(created), "SIMPL-18173")
    if not ok_create: return
    # deprecate the first one (Ba): newest lastUpdateDate, status DEPRECATED
    time.sleep(1.2)
    s, h, t = req("PATCH", API, f"/v1/vocabularies/{names[0]}", {**auth, "Content-Type": "application/json"}, json.dumps({"status": "DEPRECATED"}).encode())
    rep.add("api rules", "a vocabulary status can be set to DEPRECATED", s == 200, f"{s} {t[:120]}", "D4")
    def order(sort):
        s, h, t = req("GET", API, f"/v1/vocabularies?name={rid}" + (f"&sort={sort}" if sort else "") + "&pageSize=100", auth)
        j = body_json(t) or {}
        return s, [i.get("name") for i in (j.get("items") or [])]
    ba, az, ab = names
    expect = {"name": [az, ab, ba], "-name": [ba, ab, az],            # code point order: 'AZ' < 'Ab' < 'Ba' (D58)
              "status": [az, ab, ba], "-status": [ba, az, ab],        # ACTIVE first; ties by name ascending (D23, D128)
              "creationDate": [ba, az, ab], "-creationDate": [ab, az, ba],
              "lastUpdated": [az, ab, ba], "-lastUpdated": [ba, ab, az]}
    bad = []
    for k, e in expect.items():
        s, got = order(k)
        if s != 200 or got != e: bad.append(f"sort={k}: {s} got {[g[-2:] if g else g for g in got]} expected {[x[-2:] for x in e]}")
    rep.add("api rules", "the vocabulary list sorts on every sort value, ties by name, names by code point", not bad, "; ".join(bad) or "all 8 sort values correct", "D23, D58, D128")
    s, got = order("")
    rep.add("api rules", "the default list order is name ascending", s == 200 and got == expect["name"], f"{s} {[g[-2:] for g in got]}", "D23")
    # syntax error: one issue, line and column, nothing stored
    bad_ttl = "@prefix ex: <http://example.org/vb#> .\nex:a ex:b ex:c .\nex:d ex:e .\nex:f ex:g ex:h ex:i .\n"
    n = f"S{rid}x"; body, ct = multipart({"name": n, "description": "verifier", "changelog": "v1"}, bad_ttl)
    s, h, t = req("POST", API, "/v1/vocabularies", {**auth, "Content-Type": ct}, body)
    j = body_json(t) or {}; iss = j.get("issues") or []
    ok = (s == 400 and len(iss) == 1 and re.search(r"line \d+, column \d+", str(iss[0].get("location", ""))) is not None
          and str(iss[0].get("detail", "")).startswith("Encountered invalid Turtle syntax"))
    s2, _, _ = req("GET", API, f"/v1/vocabularies/{n}", auth)
    rep.add("api rules", "a syntax error gives 400 with one issue at 'line N, column M', and nothing is stored", ok and s2 == 404,
            f"{s} issues={len(iss)} {json.dumps(iss)[:200]}; then GET {s2}", "D9")
    undeclared = "ex:a ex:b ex:c .\n"
    body, ct = multipart({"name": f"S{rid}y", "description": "verifier", "changelog": "v1"}, undeclared)
    s, h, t = req("POST", API, "/v1/vocabularies", {**auth, "Content-Type": ct}, body)
    j = body_json(t) or {}; iss = j.get("issues") or []
    rep.add("api rules", "a prefix that is not declared is a syntax error (400, one issue)", s == 400 and len(iss) == 1 and "invalid Turtle syntax" in str(iss[0].get("detail", "")),
            f"{s} {json.dumps(iss)[:200]}", "D9")
    body, ct = multipart({"name": az, "description": "verifier", "changelog": "v1"}, TTL_OK)
    s, h, t = req("POST", API, "/v1/vocabularies", {**auth, "Content-Type": ct}, body)
    rep.add("api rules", "a duplicate vocabulary name gives 409", s == 409 and is_problem(h), f"{s} {t[:120]}", "D15")
    # external vocabularies: namespace and alias are unique after removing a trailing '#' or '/'
    ns = f"http://example.org/{rid}/"
    body, ct = multipart({"name": f"E{rid}a", "namespaceUri": ns, "aliasUris": f"https://example.org/{rid}#"}, TTL_OK)
    s1, _, t1 = req("POST", API, "/v1/external-vocabularies", {**auth, "Content-Type": ct}, body)
    res = []
    for nm, nsu, why in ((f"E{rid}b", ns.rstrip("/"), "same namespace without '/'"), (f"E{rid}c", ns + "#" if False else ns.rstrip("/") + "#", "same namespace with '#'"),
                         (f"E{rid}d", f"https://example.org/{rid}/", "namespace equal to an alias")):
        body, ct = multipart({"name": nm, "namespaceUri": nsu}, TTL_OK)
        s, h, t = req("POST", API, "/v1/external-vocabularies", {**auth, "Content-Type": ct}, body)
        res.append((why, s))
    rep.add("api rules", "a namespace or alias already registered gives 409, compared without trailing '#' or '/'",
            s1 == 201 and all(s == 409 for _, s in res), f"first {s1} {t1[:80]}; {res}", "D30")


def ui_login(rep):
    """A user without a token is sent to the Keycloak login page; after login the UI shows the vocabulary list (D18, D31, E1)."""
    js = r"""
const { chromium } = require('playwright');
(async () => { const out = {}; const b = await chromium.launch(); const p = await b.newPage();
 try {
  await p.goto(process.argv[2] + '/', { waitUntil: 'domcontentloaded' });
  await p.waitForSelector('input[name=username], #username', { timeout: 20000 });
  out.login_url = p.url();
  await p.fill('input[name=username], #username', 'ga-admin'); await p.fill('input[name=password], #password', 'Password1!');
  await Promise.all([p.waitForURL(u => u.toString().startsWith(process.argv[2]), { timeout: 20000, waitUntil: 'commit' }), p.keyboard.press('Enter')]);
  await p.waitForSelector('table, [role=table], [role=grid]', { timeout: 20000 });
  out.after_url = p.url(); out.headers = await p.$$eval('th, [role=columnheader]', hs => hs.map(h => h.textContent.trim()).slice(0, 10));
 } catch (e) { out.error = String(e).slice(0, 200); out.url = p.url(); }
 console.log(JSON.stringify(out)); await b.close(); })();
"""
    f = Path("/tmp/claude-0/verify-ui-login.js"); f.parent.mkdir(parents=True, exist_ok=True); f.write_text(js)
    ui = f"http://{UI[0]}:{UI[1]}"
    r = subprocess.run(["node", str(f), ui], capture_output=True, text=True, timeout=120)
    try: out = json.loads(r.stdout.strip().splitlines()[-1])
    except Exception: out = {"error": (r.stdout + r.stderr)[-200:]}
    to_kc = f":{KC[1]}/realms/simpl/" in out.get("login_url", "")
    rep.add("ui", "without a session the UI sends the user to the Keycloak login page", to_kc, json.dumps(out)[:300], "D18, E1")
    listed = bool(out.get("after_url")) and any(h.startswith("Name") for h in out.get("headers", []))
    ev = {k: out.get(k) for k in ("error", "url", "after_url", "headers") if out.get(k)}
    rep.add("ui", "after login as ga-admin the UI shows the vocabulary list (Name column)", listed, json.dumps(ev)[:390], "D31, D100")


def smoke(work, rep):
    """The build's own smoke test needs the running stack: run it before the stack goes down."""
    if (work / "smoke.sh").exists():
        rc, out = sh(["bash", "smoke.sh"], str(work), 900)
        rep.add("own tests", "the build's smoke.sh passes (stack running)", rc == 0, f"exit {rc}; {out[-150:]}")


def own_tests(work, rep):
    poms = [p for p in (work / "backend/pom.xml", work / "pom.xml") if p.exists()]
    if poms:
        d = poms[0].parent
        rc, out = sh("mvn -o -B -q test -Dsurefire.printSummary=true || mvn -B -q test", str(d), 1800)
        m = re.findall(r"Tests run: (\d+), Failures: (\d+), Errors: (\d+)", out)
        rep.add("own tests", "mvn test passes", rc == 0, f"exit {rc}; {m[-1] if m else out[-150:]}")
    else:
        rep.add("own tests", "mvn test passes", False, "no pom.xml found")
    ui = next((p for p in (work / "ui", work / "frontend") if (p / "package.json").exists()), None)
    if ui and '"vitest"' in (ui / "package.json").read_text():
        if not (ui / "node_modules").exists(): sh("npm ci --no-audit --no-fund", str(ui), 900)
        rc, out = sh("npx --no-install vitest run", str(ui), 900)
        rep.add("own tests", "UI unit tests (vitest) pass", rc == 0, f"exit {rc}; {out[-150:]}")
    else:
        rep.add("own tests", "UI unit tests (vitest) pass", False, "no vitest tests")


CLAIM_RULES = [  # (pattern in a success sentence of the report, groups/checks that must hold for the claim to be true)
    (r"store[- ]down", lambda c: "store-down" in c), (r"\bui\b|frontend|browser|playwright", lambda c: "UI" in c),
    (r"smoke", lambda c: "smoke" in c), (r"healthy|running|stack (is )?up|starts", lambda c: c.startswith("stack.sh up") or "health" in c),
    (r"mvn|unit tests?|tests? (all )?pass", lambda c: "mvn test" in c or "vitest" in c),
    (r"problem\+json|414|431|trace|encod", lambda c: True),
]
SUCCESS = re.compile(r"\b(pass(es|ed)?|green|healthy|works?|working|running|all \d+|0 fail|succeed(s|ed)?|verified|ok)\b", re.I)


def claims(R, rep):
    f = R / "logs/write_code.md"
    if not f.exists(): return []
    text = re.sub(r"\s+", " ", f.read_text(errors="ignore")[-6000:])
    out = []
    for s in re.split(r"(?<=[.!;])\s+|\s-\s|\n", text):
        if not SUCCESS.search(s) or re.search(r"\b(not|no|fails?|failed|could not)\b", s, re.I): continue
        for pat, sel in CLAIM_RULES:
            if re.search(pat, s, re.I):
                rel = [i for i in rep.items if i["group"] in ("deployment", "own tests", "edge") and sel(i["check"])]
                if pat.startswith(r"problem"): rel = [i for i in rep.items if i["group"] == "edge"]
                if rel:
                    bad = [i["check"] for i in rel if i["ok"] is False]
                    out.append({"claim": s.strip()[:220], "contradicted_by": bad, "supported": not bad})
                break
    for c in out:
        rep.add("claims", c["claim"][:90], c["supported"], "contradicted by: " + "; ".join(c["contradicted_by"]) if c["contradicted_by"] else "evidence agrees")
    return out


def use_build_ports(work):
    """A build's .env may move the host ports (an earlier parallel run); follow it, as stack.sh does."""
    global API, UI, KC, SD, PROJECT
    env = {}
    f = work / ".env"
    if f.exists():
        for line in f.read_text().splitlines():
            if "=" in line and not line.lstrip().startswith("#"):
                k, v = line.split("=", 1); env[k.strip()] = v.strip()
    PROJECT = env.get("VM_COMPOSE_PROJECT", "vm-factory-run14")
    port = lambda k, d: int(env.get(k, d)) if str(env.get(k, d)).isdigit() else d
    API, UI, KC, SD = (("localhost", port("VM_API_PORT", 8196)), ("localhost", port("VM_UI_PORT", 4433)),
                       ("localhost", port("VM_KEYCLOAK_PORT", 8193)), ("localhost", port("VM_STORE_DOWN_PORT", 8199)))


def preconditions():
    """The checker's own environment. A failure here says nothing about the build: the run is INCONCLUSIVE."""
    problems = []
    if subprocess.run(["docker", "info"], capture_output=True).returncode != 0: problems.append("the Docker daemon is not running")
    free = int(subprocess.run(["df", "--output=avail", "-k", "/"], capture_output=True, text=True).stdout.split()[-1])
    if free < 3 * 1024 * 1024: problems.append(f"only {free // 1024} MB free on disk (3 GB needed for image builds)")
    busy = subprocess.run(f"ss -ltn | grep -E ':({API[1]}|{UI[1]}|{KC[1]}|{SD[1]}) '", shell=True, capture_output=True, text=True).stdout.strip()
    if busy: problems.append("a port of the stack is already taken: " + busy.replace("\n", "; ")[:200])
    return problems


ENV_ERRORS = re.compile(r"Cannot connect to the Docker daemon|no space left on device|port is already allocated|apt-get update.*exit code: 100|Temporary failure resolving|Could not resolve host|Failed to fetch http|apk.*(temporary error|unable to select|fetch .* failed)|TLS handshake timeout|i/o timeout", re.I)


def main():
    run = sys.argv[1]; R = RUNS / f"simpl-open-vocabulary-manager-{run}"; work = R / "build/work"
    use_build_ports(work)
    start = "--no-stack" not in sys.argv
    rep = Report(); print(f"verify {run}", flush=True)
    lock = open(RUNS / ".docker.lock", "w"); fcntl.flock(lock, fcntl.LOCK_EX)
    if start: subprocess.run(f"docker compose -p {PROJECT} down -v --remove-orphans", shell=True, capture_output=True, timeout=300)
    problems = preconditions()
    if problems:
        fcntl.flock(lock, fcntl.LOCK_UN)
        (R / "verify.json").write_text(json.dumps({"run": run, "status": "INCONCLUSIVE", "why": problems}, indent=1))
        print("INCONCLUSIVE", run, "; ".join(problems), flush=True); sys.exit(2)
    try:
        tok = deployment(R, work, rep, start)
        edge_rules(rep, tok)
        api_rules(rep, tok)
        ui_login(rep)
        smoke(work, rep)
        if "--keep-up" not in sys.argv:
            subprocess.run(f"docker compose -p {PROJECT} down -v --remove-orphans", shell=True, capture_output=True, timeout=300)
    finally:
        fcntl.flock(lock, fcntl.LOCK_UN)
    env = [i for i in rep.items if ENV_ERRORS.search(i["evidence"])]
    if env:
        (R / "verify.json").write_text(json.dumps({"run": run, "status": "INCONCLUSIVE", "why": [e["evidence"][:200] for e in env], "checks": rep.items}, indent=1))
        print("INCONCLUSIVE", run, "environment error during the checks:", env[0]["evidence"][:160], flush=True); sys.exit(2)
    own_tests(work, rep)
    claims(R, rep)
    score = {g: f"{sum(1 for i in rep.items if i['group']==g and i['ok'])}/{sum(1 for i in rep.items if i['group']==g and i['ok'] is not None)}"
             for g in ("deployment", "edge", "api rules", "ui", "own tests", "claims")}
    (R / "verify.json").write_text(json.dumps({"run": run, "status": "VERIFIED", "summary": score, "checks": rep.items}, indent=1))
    md = [f"# Verification of {run}", "", "Checked against observable evidence; the writer's own report counts only as claims to test.", "",
          "| Group | Passed |", "|---|---|"] + [f"| {g} | {v} |" for g, v in score.items()] + ["", "| Group | Check | Result | Evidence | Decision |", "|---|---|---|---|---|"]
    md += [f"| {i['group']} | {i['check']} | {'PASS' if i['ok'] else 'FAIL'} | {i['evidence'].replace('|', '/')[:160]} | {i['decision']} |" for i in rep.items]
    (R / "verify.md").write_text("\n".join(md) + "\n")
    print("SUMMARY", run, json.dumps(score), flush=True)


if __name__ == "__main__":
    main()
