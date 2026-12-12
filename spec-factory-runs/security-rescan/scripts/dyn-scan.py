#!/usr/bin/env python3
"""Dynamic security checks against a RUNNING build (judge side; the writer never sees them).
  1. Schemathesis contract fuzzing: Barry's pipeline/fuzz_api.py (fuzz section of build.yaml, fuzz-known.yaml).
  2. OWASP ZAP API scan: imports the OpenAPI, actively attacks every operation as ga-admin.
     ZAP talks to a local relay (port 8296) that puts a fresh token on every request, because most builds
     issue 5-minute tokens and the scan takes longer.
  3. OWASP ZAP baseline scan of the UI (passive: headers, cookies, CSP, information leaks).
Results: RUN/security/{zap-api,zap-ui}.{json,html}, RUN/report/fuzz*, and a "dynamic" section in RUN/judge-security.json.
Usage: dyn-scan.py RUN   (the stack must be up: API 8196, Keycloak 8193, UI 4433)"""
import json, os, shutil, subprocess, sys, threading, time, urllib.parse, urllib.request, collections, http.server, socketserver
from pathlib import Path

RUNS = Path.home() / "src/spec-factory-runs"
PROJ = Path.home() / "src/simpl-local/simpl-spec-factory"
VENV = Path.home() / ".cache/sec-venv/bin"
ZAP = "zaproxy/zap-stable"
API, UI, RELAY = "http://localhost:8196", "http://localhost:4433", 8296
TOKEN_URL = "http://localhost:8193/realms/simpl/protocol/openid-connect/token"


class Tok:
    def __init__(self): self.v, self.t = None, 0
    def get(self):
        if time.time() - self.t > 60:  # every minute: shorter than any lifespan except the 10 s test client
            data = urllib.parse.urlencode({"grant_type": "password", "client_id": "vocabulary-tests", "username": "ga-admin",
                                           "password": "Password1!", "scope": "openid"}).encode()  # decision E1 test user
            with urllib.request.urlopen(urllib.request.Request(TOKEN_URL, data=data), timeout=20) as r:
                self.v, self.t = json.load(r)["access_token"], time.time()
        return self.v
TOK = Tok()


class Relay(http.server.BaseHTTPRequestHandler):
    def _go(self):
        n = int(self.headers.get("Content-Length") or 0)
        body = self.rfile.read(n) if n else None
        h = {k: v for k, v in self.headers.items() if k.lower() not in ("host", "authorization", "content-length", "connection")}
        h["Authorization"] = "Bearer " + TOK.get()
        req = urllib.request.Request(API + self.path, data=body, headers=h, method=self.command)
        try:
            r = urllib.request.urlopen(req, timeout=60); code, hdrs, data = r.status, r.headers.items(), r.read()
        except urllib.error.HTTPError as e:
            code, hdrs, data = e.code, e.headers.items(), e.read()
        except Exception as e:
            code, hdrs, data = 502, [], str(e).encode()
        self.send_response(code)
        for k, v in hdrs:
            if k.lower() not in ("transfer-encoding", "connection", "content-length"): self.send_header(k, v)
        self.send_header("Content-Length", str(len(data))); self.end_headers(); self.wfile.write(data)
    do_GET = do_POST = do_PUT = do_PATCH = do_DELETE = do_HEAD = do_OPTIONS = do_TRACE = _go
    def log_message(self, *a): pass


def zap_summary(f):
    if not f.exists(): return {"error": "no report"}
    d = json.loads(f.read_text())
    risk = {"3": "high", "2": "medium", "1": "low", "0": "info"}
    c, alerts = collections.Counter(), []
    for site in d.get("site", []):
        for a in site.get("alerts", []):
            r = risk.get(str(a.get("riskcode")), "?"); c[r] += 1
            alerts.append([r, a.get("pluginid"), a.get("name"), int(a.get("count") or len(a.get("instances", [])))])
    return {"alerts_by_risk": dict(c), "alerts": sorted(alerts, key=lambda x: ["high", "medium", "low", "info", "?"].index(x[0]))}


def zap(args, out, name, extra_env=()):
    if not subprocess.run(["docker", "image", "inspect", ZAP], capture_output=True).returncode == 0:
        return {"skipped": "ZAP image not present; sec-rescan pulls it when there is disk space"}
    cmd = ["docker", "run", "--rm", "--network", "host", "-v", f"{out}:/zap/wrk:rw", *extra_env, ZAP, *args, "-J", f"{name}.json", "-r", f"{name}.html", "-I"]
    p = subprocess.run(cmd, capture_output=True, text=True, timeout=3600)
    (out / f"{name}-console.txt").write_text((p.stdout + p.stderr)[-100000:])
    return zap_summary(out / f"{name}.json")


def main(run):
    R = RUNS / f"simpl-open-vocabulary-manager-{run}"
    out = R / "security"; out.mkdir(exist_ok=True); os.chmod(out, 0o777)
    res = {"time": time.strftime("%Y-%m-%d %H:%M UTC", time.gmtime())}
    try:
        TOK.get()
    except Exception as e:
        res["error"] = f"no token from Keycloak: {e}"
        return finish(R, res)
    # 1. Schemathesis (Barry's step 70 fuzz)
    p = subprocess.run([sys.executable, str(Path.home() / "src/spec-factory/pipeline/fuzz_api.py"), "vocabulary-manager", str(R)],
                       cwd=PROJ, env={**os.environ, "SCHEMATHESIS": str(VENV / "schemathesis"), "PYTHONPATH": str(Path.home() / "src/spec-factory/pipeline")},
                       capture_output=True, text=True, timeout=1800)
    try: res["fuzz"] = json.loads((R / "report/fuzz.json").read_text())["summary"]
    except Exception: res["fuzz"] = {"error": (p.stdout + p.stderr)[-1500:]}
    # 2. ZAP API scan through the token relay
    spec = R / "tests/input/specs/api/vocabulary_openapi-tier1.yaml"
    shutil.copy(spec, out / "openapi.yaml"); os.chmod(out / "openapi.yaml", 0o666)
    srv = socketserver.ThreadingTCPServer(("127.0.0.1", RELAY), Relay); srv.daemon_threads = True
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    try:
        res["zap_api"] = zap(["zap-api-scan.py", "-t", "/zap/wrk/openapi.yaml", "-f", "openapi", "-O", f"http://localhost:{RELAY}/v1", "-z", "-config scanner.maxScanDurationInMins=30 -config scanner.threadPerHost=4"], out, "zap-api")
    finally:
        srv.shutdown(); srv.server_close()
    # 3. ZAP baseline on the UI
    res["zap_ui"] = zap(["zap-baseline.py", "-t", UI, "-m", "3", "-T", "10"], out, "zap-ui")
    finish(R, res)


def finish(R, res):
    f = R / "judge-security.json"
    d = json.loads(f.read_text()) if f.exists() else {}
    d["dynamic"] = res
    f.write_text(json.dumps(d, indent=1))
    z = lambda k: res.get(k, {}).get("alerts_by_risk")
    print(R.name.split("-")[-1], "fuzz", {k: res.get("fuzz", {}).get(k) for k in ("operations", "findings", "server_errors")},
          "zap-api", z("zap_api"), "zap-ui", z("zap_ui"), res.get("error", ""), flush=True)


if __name__ == "__main__":
    main(sys.argv[1])
