#!/usr/bin/env python3
"""Local guard between a third-party agent harness (Mistral Vibe) and Ollama cloud's OpenAI-compatible API.

Enforces the account rules that the harness itself does not know about:
- never retry a 5xx: an upstream 5xx (a 502 above all) is handed back as 400, which harnesses do not retry,
  because the first request may still be running and billed;
- at most MAX_PARALLEL requests at once (the account allows 3 across all sessions);
- streaming is passed through chunk by chunk; non-streaming chat requests are refused.
The agent proxy injects the Ollama key for ollama.com, so the harness sends a dummy bearer token.

  ollama-guard.py [--port 11435] [--parallel 2] [--log FILE]
  ollama-guard.py [--trace-dir DIR | --no-trace]   saves (by default in spec-factory-runs/ollama-trace) each chat answer's reasoning, text and tool calls, one JSON line per
      request in DIR/<date>.jsonl (the reasoning the model streams in delta.reasoning, reasoning_content or thinking;
      harnesses such as Vibe do not keep it). The stream is passed on unchanged; the record is written after it ends.
  ollama-guard.py --upstream https://integrate.api.nvidia.com --port 11437 --allow-nonstream --log FILE
      (a pass-through for clients whose HTTP library ignores HTTPS_PROXY, e.g. aiohttp in LangChain's NVIDIA client,
      so the agent proxy can inject the key; same no-5xx-retry and parallel rules)
"""
import argparse, http.server, json, socketserver, threading, time, urllib.error, urllib.request

p = argparse.ArgumentParser()
p.add_argument("--upstream", default="https://ollama.com")
p.add_argument("--allow-nonstream", action="store_true", help="allow non-streaming chat requests (not on Ollama)")
p.add_argument("--retry-429", action="store_true",
               help="retry upstream 429s with growing pauses (NVIDIA's free tier: a 429 is refused unprocessed; never on Ollama)")
p.add_argument("--port", type=int, default=11435)
p.add_argument("--parallel", type=int, default=2)
p.add_argument("--log", default="/root/src/spec-factory-runs/ollama-guard.log")
p.add_argument("--trace-dir", default="/root/src/spec-factory-runs/ollama-trace",
               help="save reasoning, text and tool calls of every chat answer here (on by default from 16 Dec)")
p.add_argument("--no-trace", action="store_true")
a = p.parse_args()
UPSTREAM = a.upstream.rstrip("/")
if a.no_trace: a.trace_dir = None
SLOTS = threading.Semaphore(a.parallel)
LOCK = threading.Lock()


def trace(info, body, raw):
    """One JSON line for a finished streamed chat answer: reasoning, text, tool calls, usage."""
    import os
    reasoning, content, tools, usage, fields = [], [], {}, None, set()
    for line in raw.decode("utf-8", "replace").splitlines():
        if not line.startswith("data:") or line.strip() == "data: [DONE]": continue
        try: ev = json.loads(line[5:])
        except ValueError: continue
        usage = ev.get("usage") or usage
        for ch in ev.get("choices") or []:
            d = ch.get("delta") or {}
            for k in ("reasoning", "reasoning_content", "thinking"):
                if d.get(k): reasoning.append(d[k]); fields.add(k)
            if d.get("content"): content.append(d["content"])
            for tc in d.get("tool_calls") or []:
                t = tools.setdefault(tc.get("index", 0), {"name": "", "arguments": ""})
                f = tc.get("function") or {}
                t["name"] += f.get("name") or ""; t["arguments"] += f.get("arguments") or ""
    last_user = next((m.get("content") for m in reversed(body.get("messages") or []) if m.get("role") in ("user", "tool")), "")
    rec = {"time": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()), "model": body.get("model"),
           "effort": body.get("reasoning_effort"), "messages": len(body.get("messages") or []),
           "reasoning_fields": sorted(fields), "reasoning": "".join(reasoning), "content": "".join(content),
           "tool_calls": [{"name": t["name"], "arguments": t["arguments"][:2000]} for _, t in sorted(tools.items())],
           "last_input": (last_user if isinstance(last_user, str) else json.dumps(last_user))[:1000], "usage": usage}
    os.makedirs(a.trace_dir, exist_ok=True)
    with LOCK, open(os.path.join(a.trace_dir, time.strftime("%Y-%m-%d", time.gmtime()) + ".jsonl"), "a") as f:
        f.write(json.dumps(rec) + "\n")


def log(msg):
    with LOCK, open(a.log, "a") as f:
        f.write(time.strftime("%Y-%m-%d %H:%M:%S ") + msg + "\n")


class H(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *args):
        pass

    def fail(self, code, msg):
        body = json.dumps({"error": {"message": msg, "type": "guard"}}).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def forward(self, method):
        if not self.path.startswith("/v1/"):
            return self.fail(404, "guard: only /v1/ is forwarded")
        n = int(self.headers.get("Content-Length") or 0)
        data = self.rfile.read(n) if n else None
        info = ""; body = None
        if data and self.path.endswith("/chat/completions"):
            try:
                body = json.loads(data)
            except ValueError:
                return self.fail(400, "guard: request body is not JSON")
            if not body.get("stream") and not a.allow_nonstream:
                return self.fail(400, "guard: non-streaming chat requests are not allowed on this account")
            info = f" model={body.get('model')} effort={body.get('reasoning_effort')} msgs={len(body.get('messages') or [])}"
        headers = {"Content-Type": self.headers.get("Content-Type", "application/json"),
                   "Authorization": "Bearer proxy-injected", "Accept": self.headers.get("Accept", "*/*")}
        t0 = time.time()
        with SLOTS:
            waited = time.time() - t0
            req = urllib.request.Request(UPSTREAM + self.path, data=data, headers=headers, method=method)
            try:
                for n in range(12 if a.retry_429 else 1):
                    try:
                        resp = urllib.request.urlopen(req, timeout=1800)   # 1800 s = longest silence allowed between chunks
                        break
                    except urllib.error.HTTPError as e:
                        if e.code != 429 or not a.retry_429 or n == 11: raise
                        pause = min(10 * (n + 1), 60); log(f"{method} {self.path}{info} -> upstream 429, retry {n + 1} in {pause}s")
                        e.read(); time.sleep(pause)
            except urllib.error.HTTPError as e:
                detail = e.read()[:400].decode("utf-8", "replace")
                code = 400 if e.code >= 500 else e.code
                log(f"{method} {self.path}{info} -> upstream {e.code}, returned {code} (not retried): {detail}")
                return self.fail(code, f"guard: upstream returned {e.code}; not retried on purpose. {detail}")
            except Exception as e:  # timeouts and connection errors: report, never retry
                log(f"{method} {self.path}{info} -> error {e!r} (not retried)")
                return self.fail(400, f"guard: upstream request failed ({e!r}); not retried on purpose")
            with resp:
                self.send_response(resp.status)
                for k, v in resp.headers.items():
                    if k.lower() not in ("transfer-encoding", "connection", "content-length", "content-encoding"):
                        self.send_header(k, v)
                self.send_header("Transfer-Encoding", "chunked")
                self.end_headers()
                total = 0; keep = [] if (a.trace_dir and body is not None) else None
                try:
                    while True:
                        chunk = resp.read1(65536)
                        if not chunk:
                            break
                        total += len(chunk)
                        if keep is not None: keep.append(chunk)
                        self.wfile.write(b"%x\r\n%s\r\n" % (len(chunk), chunk))
                        self.wfile.flush()
                    self.wfile.write(b"0\r\n\r\n")
                    self.wfile.flush()
                except (BrokenPipeError, ConnectionResetError):
                    log(f"{method} {self.path}{info} -> client went away after {total} bytes")
                    if keep is not None:   # an agent stopped mid-answer: keep what it had thought so far
                        try: trace(info + " cut", body, b"".join(keep))
                        except Exception as e: log(f"trace failed: {e!r}")
                    return
        log(f"{method} {self.path}{info} -> {resp.status}, {total} bytes, waited {waited:.0f}s, took {time.time() - t0:.0f}s")
        if keep is not None and resp.status == 200:
            try: trace(info, body, b"".join(keep))
            except Exception as e: log(f"trace failed: {e!r}")

    def do_POST(self):
        self.forward("POST")

    def do_GET(self):
        self.forward("GET")


class S(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True
    allow_reuse_address = True


if __name__ == "__main__":
    log(f"guard listening on 127.0.0.1:{a.port} -> {UPSTREAM}, {a.parallel} at once")
    S(("127.0.0.1", a.port), H).serve_forever()
