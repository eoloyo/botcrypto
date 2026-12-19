#!/usr/bin/env python3
"""Local adapter: OpenAI chat-completions clients (Freehand, OpenHands via LiteLLM) -> Mistral's API.

Mistral's reasoning models stream `delta.content` as a list of parts ({"type": "thinking", "thinking": [...]},
{"type": "text", "text": ...}); OpenAI clients expect a string. This adapter rewrites each streamed chunk: text parts
become `content`, thinking parts become `reasoning_content`. In requests it drops `reasoning_content` /
`reasoning_details` from earlier assistant messages (Mistral does not take them back). Nothing else is changed.

Listens on 127.0.0.1:PORT (default 18080), forwards to https://api.mistral.ai through the environment's HTTPS proxy,
which injects the real API key: the Authorization header the client sends is passed on as is (a placeholder).
Usage: mistral-openai-adapter.py [PORT]
"""
import http.server, json, os, socketserver, ssl, sys, time, urllib.request

UP = "https://api.mistral.ai"
CA = "/root/.ccr/ca-bundle.crt"
CTX = ssl.create_default_context(cafile=CA if os.path.exists(CA) else None)
OPENER = urllib.request.build_opener(urllib.request.ProxyHandler(), urllib.request.HTTPSHandler(context=CTX))

def text_of(parts, kind):
    out = []
    for p in parts if isinstance(parts, list) else []:
        if not isinstance(p, dict): continue
        if kind == "text" and p.get("type") == "text": out.append(p.get("text") or "")
        if kind == "thinking" and p.get("type") == "thinking":
            t = p.get("thinking")
            out.append("".join(x.get("text", "") for x in t if isinstance(x, dict)) if isinstance(t, list) else (t or ""))
    return "".join(out)

def fix_chunk(obj):
    for ch in obj.get("choices") or []:
        for key in ("delta", "message"):
            d = ch.get(key)
            if isinstance(d, dict) and isinstance(d.get("content"), list):
                parts = d["content"]
                d["content"] = text_of(parts, "text") or None
                th = text_of(parts, "thinking")
                if th: d["reasoning_content"] = th
                if d["content"] is None: d.pop("content")
    return obj

def fix_request(body):
    for m in body.get("messages") or []:
        m.pop("reasoning_content", None); m.pop("reasoning_details", None); m.pop("reasoning", None)
    return body

def log_usage(u):
    if not u: return
    with open(os.environ.get("ADAPTER_LOG", "/tmp/mistral-adapter.log"), "a") as lf:
        lf.write(json.dumps({"t": time.strftime("%H:%M:%S"), "usage": {k: u.get(k) for k in ("prompt_tokens", "completion_tokens", "total_tokens")},
                             "cached": (u.get("prompt_tokens_details") or {}).get("cached_tokens")}) + "\n")

class H(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def log_message(self, *a): pass
    def _fwd(self, method):
        n = int(self.headers.get("Content-Length") or 0); raw = self.rfile.read(n) if n else None
        stream = False
        if raw and "json" in (self.headers.get("Content-Type") or ""):
            try:
                b = fix_request(json.loads(raw)); stream = bool(b.get("stream"))
                if "reasoning_effort" not in b and os.environ.get("MISTRAL_EFFORT") and "messages" in b:
                    b["reasoning_effort"] = os.environ["MISTRAL_EFFORT"]     # client sent none: the run's effort
                raw = json.dumps(b).encode()
                with open(os.environ.get("ADAPTER_LOG", "/tmp/mistral-adapter.log"), "a") as lf:
                    lf.write(json.dumps({"t": time.strftime("%H:%M:%S"), "model": b.get("model"), "effort": b.get("reasoning_effort"),
                                         "stream": stream, "messages": len(b.get("messages") or []), "tools": len(b.get("tools") or [])}) + "\n")
            except Exception: pass
        path = self.path if self.path.startswith("/v1") else "/v1" + self.path
        req = urllib.request.Request(UP + path, data=raw, method=method)
        for k in ("Authorization", "Content-Type", "Accept"):
            if self.headers.get(k): req.add_header(k, self.headers[k])
        try:
            r = OPENER.open(req, timeout=900)
        except urllib.error.HTTPError as e:
            r = e
            with open(os.environ.get("ADAPTER_LOG", "/tmp/mistral-adapter.log"), "a") as lf:
                lf.write(json.dumps({"t": time.strftime("%H:%M:%S"), "status": e.code}) + "\n")   # the monitor stops runs on 429/402
        self.send_response(r.status if hasattr(r, "status") else r.code)
        ctype = r.headers.get("Content-Type", "application/json")
        self.send_header("Content-Type", ctype)
        if stream and "event-stream" in ctype:
            self.send_header("Transfer-Encoding", "chunked"); self.end_headers()
            def out(b):
                self.wfile.write(f"{len(b):x}\r\n".encode() + b + b"\r\n"); self.wfile.flush()
            usage = None
            for line in r:
                s = line.decode(errors="replace")
                if s.startswith("data: ") and s.strip() != "data: [DONE]":
                    try:
                        o = json.loads(s[6:]); usage = o.get("usage") or usage; s = "data: " + json.dumps(fix_chunk(o)) + "\n"
                    except Exception: pass
                out(s.encode())
            out(b""); log_usage(usage)
            return
        data = r.read()
        if "json" in ctype:
            try:
                o = json.loads(data); log_usage(o.get("usage")); data = json.dumps(fix_chunk(o)).encode()
            except Exception: pass
        self.send_header("Content-Length", str(len(data))); self.end_headers(); self.wfile.write(data)
    def do_POST(self): self._fwd("POST")
    def do_GET(self): self._fwd("GET")

class S(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True; allow_reuse_address = True

if __name__ == "__main__":
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 18080
    S(("127.0.0.1", port), H).serve_forever()
