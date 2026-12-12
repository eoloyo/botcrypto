#!/usr/bin/env python3
"""Schemathesis + OWASP ZAP against a RUNNING build (API 8196, Keycloak 8193, UI 4433). Adapted from dyn-scan.py.

Differences from dyn-scan.py, for this machine:
  - ZAP runs on Docker's default bridge network, never with host networking (the session's egress proxy listens on
    the host's 127.0.0.1 and must not be reachable from containers). ZAP reaches the stack through relays that bind
    on the docker0 address (172.17.0.1): an HTTP relay that adds a fresh bearer token to the API (8296), and a plain
    TCP relay to the UI (4433).
  - Schemathesis uses a second relay (8297, host loopback) that only swaps the placeholder "Bearer RELAY" for a fresh
    token, so the auth checks (requests without or with a broken token) still reach the API unchanged.
  - The realm is found from the build's Keycloak import files.
Usage: rescan-dynamic.py RUN"""
import collections, http.server, json, os, re, shutil, socket, socketserver, subprocess, sys, tempfile, threading, time
import urllib.error, urllib.parse, urllib.request
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parent))
from rescan_common import work, load, save, keep_raw

ZAP = "zaproxy/zap-stable"
SCHEMATHESIS = "/root/scan/venv/bin/schemathesis"
API, KC, UI_PORT = "http://127.0.0.1:8196", "http://127.0.0.1:8193", 4433
BRIDGE = "172.17.0.1"
ZAP_RELAY, ST_RELAY = 8296, 8297
TIER1 = Path("/root/scan/builds/simpl-open-vocabulary-manager-sonnetcc1/security/openapi.yaml")  # the spec's tier-1 file
class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *a, **k):  # the relays pass 3xx through unchanged
        return None


NOPROXY = urllib.request.build_opener(urllib.request.ProxyHandler({}), NoRedirect())


class Tok:
    def __init__(self, realm): self.realm, self.v, self.t, self.lock = realm, None, 0, threading.Lock()

    def get(self):
        with self.lock:
            if time.time() - self.t > 60:
                self.v, self.t = token(self.realm), time.time()
            return self.v


def token(realm):
    data = urllib.parse.urlencode({"grant_type": "password", "client_id": "vocabulary-tests", "username": "ga-admin",
                                   "password": "Password1!", "scope": "openid"}).encode()  # decision E1 test user
    with NOPROXY.open(urllib.request.Request(f"{KC}/realms/{realm}/protocol/openid-connect/token", data=data), timeout=20) as r:
        return json.load(r)["access_token"]


def realms(W):
    names = []
    for f in W.rglob("*.json"):
        if "node_modules" in f.parts or f.stat().st_size > 5_000_000:
            continue
        try:
            d = json.loads(f.read_text())
        except Exception:
            continue
        if isinstance(d, dict) and isinstance(d.get("realm"), str) and "vocabulary-tests" in f.read_text():
            names.append(d["realm"])
    names = sorted(set(names), key=lambda n: (n != "simpl", len(n)))
    return names or ["simpl"]


def make_relay(tok, mode):
    class Relay(http.server.BaseHTTPRequestHandler):
        protocol_version = "HTTP/1.1"

        def _go(self):
            n = int(self.headers.get("Content-Length") or 0)
            body = self.rfile.read(n) if n else None
            h = {k: v for k, v in self.headers.items() if k.lower() not in ("host", "content-length", "connection", "accept-encoding")}
            auth = self.headers.get("Authorization")
            if (mode == "zap" and not auth) or auth == "Bearer RELAY":
                h.pop("Authorization", None); h["Authorization"] = "Bearer " + tok.get()
            req = urllib.request.Request(API + self.path, data=body, headers=h, method=self.command)
            try:
                r = NOPROXY.open(req, timeout=60); code, hdrs, data = r.status, r.headers.items(), r.read()
            except urllib.error.HTTPError as e:
                code, hdrs, data = e.code, e.headers.items(), e.read()
            except Exception as e:
                code, hdrs, data = 502, [], f"relay: {e}".encode()
            self.send_response(code)
            for k, v in hdrs:
                if k.lower() not in ("transfer-encoding", "connection", "content-length"):
                    self.send_header(k, v)
            self.send_header("Content-Length", str(len(data))); self.end_headers()
            if self.command != "HEAD":
                self.wfile.write(data)
        do_GET = do_POST = do_PUT = do_PATCH = do_DELETE = do_HEAD = do_OPTIONS = do_TRACE = _go

        def __getattr__(self, name):  # any other method (QUERY, PROPFIND, ...) goes to the API too, not a relay 501
            if name.startswith("do_"):
                return self._go
            raise AttributeError(name)

        def log_message(self, *a): pass
    return Relay


class Server(socketserver.ThreadingTCPServer):
    daemon_threads = True
    allow_reuse_address = True


def start_http_relay(host, port, tok, mode):
    srv = Server((host, port), make_relay(tok, mode))
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    return srv


class TcpRelay:
    """Plain TCP forwarder BRIDGE:port -> 127.0.0.1:port, for ZAP (in a bridge container) to reach the UI."""
    def __init__(self, host, port):
        self.s = socket.socket(); self.s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        self.s.bind((host, port)); self.s.listen(64); self.port = port; self.alive = True
        threading.Thread(target=self.loop, daemon=True).start()

    def loop(self):
        while self.alive:
            try:
                c, _ = self.s.accept()
            except OSError:
                return
            try:
                u = socket.create_connection(("127.0.0.1", self.port), timeout=10)
            except OSError:
                c.close(); continue
            for a, b in ((c, u), (u, c)):
                threading.Thread(target=self.pipe, args=(a, b), daemon=True).start()

    @staticmethod
    def pipe(a, b):
        try:
            while True:
                d = a.recv(65536)
                if not d:
                    break
                b.sendall(d)
        except OSError:
            pass
        finally:
            for x in (a, b):
                try: x.shutdown(socket.SHUT_RDWR)
                except OSError: pass

    def close(self):
        self.alive = False; self.s.close()


def zap_summary(f):
    if not f.exists():
        return {"error": "no ZAP report"}
    d = json.loads(f.read_text())
    risk = {"3": "High", "2": "Medium", "1": "Low", "0": "Informational"}
    c, alerts = collections.Counter(), []
    for site in d.get("site", []):
        for a in site.get("alerts", []):
            r = risk.get(str(a.get("riskcode")), "?"); c[r] += 1
            inst = a.get("instances", [])
            alerts.append({"risk": r, "pluginid": a.get("pluginid"), "name": a.get("name"), "confidence": a.get("confidence"),
                           "count": int(a.get("count") or len(inst)),
                           "examples": sorted({f"{i.get('method', '')} {i.get('uri', '')}" for i in inst})[:5]})
    order = ["High", "Medium", "Low", "Informational", "?"]
    alerts.sort(key=lambda x: order.index(x["risk"]))
    return {"alerts_by_risk": {k: c.get(k, 0) for k in order[:4]}, "alerts": alerts}


def zap(run, args, out, name):
    os.chmod(out, 0o777)
    cmd = ["docker", "run", "--rm", "--add-host", f"stack:{BRIDGE}", "-v", f"{out}:/zap/wrk:rw", ZAP, *args,
           "-J", f"{name}.json", "-I"]
    t0 = time.time()
    p = subprocess.run(cmd, capture_output=True, text=True, timeout=3600)
    (out / f"{name}-console.txt").write_text((p.stdout + p.stderr)[-200000:])
    res = zap_summary(out / f"{name}.json")
    res["seconds"] = int(time.time() - t0)
    res["exit_code"] = p.returncode
    if "error" in res:
        res["console_tail"] = (p.stdout + p.stderr)[-1500:]
    res["raw_kept"] = keep_raw(run, out / f"{name}.json", f"{name}.json")
    return res


def schemathesis(run, spec, out, max_time):
    rep = out / "st"
    cmd = [SCHEMATHESIS, "run", str(spec), "--url", f"http://127.0.0.1:{ST_RELAY}/v1", "-H", "Authorization: Bearer RELAY",
           "--checks", "all", "--workers", "4", "--max-time", str(max_time), "--request-timeout", "30",
           "--phases", "examples,coverage,fuzzing,stateful", "--suppress-health-check", "all", "--seed", "1",
           "--report", "junit,ndjson", "--report-dir", str(rep), "--no-color", "--warnings", "off"]
    t0 = time.time()
    p = subprocess.run(cmd, capture_output=True, text=True, timeout=max_time + 900,
                       env={**os.environ, "NO_PROXY": "*", "no_proxy": "*"})
    console = p.stdout + p.stderr
    (out / "schemathesis-console.txt").write_text(console[-300000:])
    res = {"seconds": int(time.time() - t0), "exit_code": p.returncode, "spec": str(spec.name), "max_time": max_time}
    res.update(parse_schemathesis(console, rep))
    keep_raw(run, out / "schemathesis-console.txt", "schemathesis-console.txt")
    return res


def parse_schemathesis(console, rep):
    """Count failures by check and server errors from the NDJSON event stream; fall back to the console summary."""
    by_check, server_errors, ops, examples = collections.Counter(), 0, set(), {}
    for f in rep.glob("*.ndjson"):
        for line in f.read_text().splitlines():
            try:
                ev = json.loads(line)
            except Exception:
                continue
            for key, v in ev.items():
                if not isinstance(v, dict):
                    continue
                rec = v.get("recorder") or {}
                label = rec.get("label")
                for cl in (rec.get("checks") or {}).values():
                    for c in cl:
                        if c.get("status") in ("failure", "FAILURE"):
                            fid = (c.get("name"), label, (c.get("failure_info") or {}).get("failure", {}).get("title")
                                   if isinstance(c.get("failure_info"), dict) else None)
                            if fid not in examples:
                                examples[fid] = True
                if label:
                    ops.add(label)
    # The console summary is the stable interface across versions: parse it for counts.
    m = re.search(r"=+ FAILURES =+(.*?)(=+ (WARNINGS|SUMMARY) =+)", console, re.S)
    failures_text = m.group(1) if m else ""
    groups = re.split(r"\n_{3,} (.+?) _{3,}\n", failures_text)
    failures, err_ops = [], set()
    for i in range(1, len(groups), 2):
        op, body = groups[i].strip(), groups[i + 1]
        for title in sorted(set(re.findall(r"^- (ST\d+ .+)$", body, re.M))):
            failures.append({"operation": op, "check": title.strip()})
            by_check[title.strip()] += 1
            if title.startswith(("ST101", "ST102", "ST121")):  # the three "server error" checks (5xx)
                err_ops.add(op)
    server_errors = len([o for o in err_ops if o.split(" ")[0].isupper() and o != "Stateful tests"])
    summ = {}
    sm = re.search(r"=+ SUMMARY =+(.*)", console, re.S)
    if sm:
        s = sm.group(1)
        for k, pat in (("operations_selected", r"Selected:\s+(\d+)/(\d+)"), ("operations_tested", r"Tested:\s+(\d+)"),
                       ("test_cases_generated", r"(\d+) generated"), ("failures_found_in", r"(\d+) found (\d+) unique failures")):
            mm = re.search(pat, s)
            if mm:
                summ[k] = int(mm.group(1))
        summ["summary_text"] = s.strip()[-2500:]
    mm = re.search(r"found (\d+) unique failures", sm.group(1)) if sm else None
    uniq = int(mm.group(1)) if mm else len(failures)
    return {"server_errors": server_errors, "server_error_operations": sorted(err_ops), "unique_failures": uniq, "failures_by_check": dict(by_check.most_common()),
            "failures": failures[:200], **summ}


def main(run, max_time=900):
    W = work(run)
    d = load(run)
    d["errors"] = [e for e in d["errors"] if not e.startswith(("schemathesis", "zap", "token"))]
    tmp = Path(tempfile.mkdtemp(prefix=f"dyn-{run}-", dir="/root/scan"))
    tok = None
    for realm in realms(W):
        try:
            token(realm); tok = Tok(realm); break
        except Exception as e:
            last = f"{realm}: {e}"
    if tok is None:
        d["errors"].append(f"token: no token from Keycloak ({last})")
        d["schemathesis"] = d["zap_api"] = {"skipped": "no token"}
        save(run, d); print(run, "NO TOKEN", last); return
    d["realm"] = tok.realm
    spec_src = next((p for p in (W / "docs/openapi-decided.yaml", W / "docs/api/openapi-decided.yaml") if p.exists()), TIER1)
    spec = tmp / "openapi.yaml"; shutil.copy(spec_src, spec); os.chmod(spec, 0o644)
    d["openapi"] = "build's own docs/openapi-decided.yaml" if spec_src != TIER1 else "spec tier-1 openapi (build has none)"

    if ONLY_UI:
        return ui_scan(run, d, tmp)
    st = start_http_relay("127.0.0.1", ST_RELAY, tok, "schemathesis")
    try:
        d["schemathesis"] = schemathesis(run, spec, tmp, max_time)
    except Exception as e:
        d["schemathesis"] = {"error": str(e)}; d["errors"].append(f"schemathesis: {e}")
    finally:
        st.shutdown(); st.server_close()
    save(run, d)
    print(run, "schemathesis", {k: d["schemathesis"].get(k) for k in ("server_errors", "unique_failures", "test_cases_generated")}, flush=True)

    zr = start_http_relay(BRIDGE, ZAP_RELAY, tok, "zap")
    try:
        d["zap_api"] = zap(run, ["zap-api-scan.py", "-t", "/zap/wrk/openapi.yaml", "-f", "openapi", "-O", f"http://stack:{ZAP_RELAY}/v1",
                                 "-z", "-config scanner.maxScanDurationInMins=30 -config scanner.threadPerHost=4"], tmp, "zap-api")
    except Exception as e:
        d["zap_api"] = {"error": str(e)}; d["errors"].append(f"zap api: {e}")
    finally:
        zr.shutdown(); zr.server_close()
    save(run, d)
    print(run, "zap-api", d["zap_api"].get("alerts_by_risk", d["zap_api"].get("error")), flush=True)

    ui_scan(run, d, tmp)


def ui_scheme():
    """http or https on the UI port, from a plain-text request (no TLS client involved): an HTTP server answers with
    a status line, nginx's TLS port answers 400 "plain HTTP request was sent to HTTPS port", a bare TLS server
    answers with a TLS alert (first byte 0x15) or closes."""
    try:
        with socket.create_connection(("127.0.0.1", UI_PORT), timeout=10) as c:
            c.sendall(b"GET / HTTP/1.0\r\nHost: localhost\r\n\r\n")
            r = c.recv(4096)
    except OSError:
        return None
    if r.startswith(b"HTTP/") and b"HTTPS port" not in r:
        return "http"
    return "https"


def ui_scan(run, d, tmp):
    ui = ui_scheme()
    if ui is None:
        d["zap_ui"] = {"skipped": f"nothing answers on port {UI_PORT}"}; d["errors"].append(f"zap ui: nothing on {UI_PORT}")
    else:
        try:
            tr = TcpRelay(BRIDGE, UI_PORT)
        except OSError:  # the stack already publishes the UI on all interfaces, docker0 included
            tr = None
        try:
            d["zap_ui"] = zap(run, ["zap-baseline.py", "-t", f"{ui}://stack:{UI_PORT}/", "-m", "3", "-T", "10"], tmp, "zap-ui")
            d["zap_ui"]["target"] = f"{ui}://localhost:{UI_PORT}/"
        except Exception as e:
            d["zap_ui"] = {"error": str(e)}; d["errors"].append(f"zap ui: {e}")
        finally:
            if tr: tr.close()
    save(run, d)
    print(run, "zap-ui", d["zap_ui"].get("alerts_by_risk", d["zap_ui"].get("error") or d["zap_ui"].get("skipped")), flush=True)
    shutil.rmtree(tmp, ignore_errors=True)


ONLY_UI = len(sys.argv) > 3 and sys.argv[3] == "ui"
if __name__ == "__main__":
    main(sys.argv[1], int(sys.argv[2]) if len(sys.argv) > 2 else 600)
