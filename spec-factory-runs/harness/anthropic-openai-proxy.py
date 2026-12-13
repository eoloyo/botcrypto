#!/usr/bin/env python3
"""Anthropic Messages API -> OpenAI chat completions, so Claude Code can drive a model on an OpenAI-compatible
host (here NVIDIA's integrate.api.nvidia.com). Standard library only.

- POST /v1/messages (streaming and not): system, text, tool_use, tool_result and image blocks, tools, tool_choice.
  The model's reasoning (reasoning_content) comes back as thinking blocks; thinking sent back by the client is dropped.
- POST /v1/messages/count_tokens: a rough estimate (4 characters per token).
- Every model name the client sends is mapped to --model.
- Rules as in ollama-guard.py: an upstream 5xx is returned as 400 and never retried (the first request may still be
  running); at most --parallel requests at once. 429 is passed on, so the client backs off.
The agent proxy injects the key for the upstream host, so the bearer token sent here is a placeholder.

  anthropic-openai-proxy.py --upstream https://integrate.api.nvidia.com/v1 --model nvidia/nemotron-3-ultra-550b-a55b
      [--port 11436] [--parallel 2] [--log FILE] [--max-tokens-cap 32768]
"""
import argparse, http.server, json, socketserver, threading, time, urllib.error, urllib.request, uuid

p = argparse.ArgumentParser()
p.add_argument("--upstream", required=True)
p.add_argument("--model", required=True)
p.add_argument("--port", type=int, default=11436)
p.add_argument("--parallel", type=int, default=2)
p.add_argument("--max-tokens-cap", type=int, default=32768)
p.add_argument("--log", default="/root/src/spec-factory-runs/anthropic-openai-proxy.log")
p.add_argument("--retryable", action="store_true", help="free upstreams only (NVIDIA): report upstream 5xx and connection errors as 529 overloaded, which the client retries. Never on Ollama, where a retry may be billed twice")
a = p.parse_args()
SLOTS = threading.Semaphore(a.parallel)
LOCK = threading.Lock()


def log(msg):
    with LOCK, open(a.log, "a") as f:
        f.write(time.strftime("%Y-%m-%d %H:%M:%S ") + msg + "\n")


def text_of(content):
    if isinstance(content, str):
        return content
    out = []
    for b in content or []:
        if b.get("type") == "text":
            out.append(b.get("text", ""))
        elif b.get("type") == "tool_result":
            out.append(text_of(b.get("content")))
    return "\n".join(out)


def to_openai(req):
    msgs = []
    sys_ = req.get("system")
    if sys_:
        msgs.append({"role": "system", "content": text_of(sys_)})
    for m in req.get("messages", []):
        c = m.get("content")
        if isinstance(c, str):
            msgs.append({"role": m["role"], "content": c})
            continue
        if m["role"] == "assistant":
            text, calls = [], []
            for b in c:
                if b.get("type") == "text":
                    text.append(b.get("text", ""))
                elif b.get("type") == "tool_use":
                    calls.append({"id": b["id"], "type": "function",
                                  "function": {"name": b["name"], "arguments": json.dumps(b.get("input") or {})}})
            om = {"role": "assistant", "content": "".join(text) or None}
            if calls:
                om["tool_calls"] = calls
            msgs.append(om)
        else:
            parts = []
            for b in c:
                t = b.get("type")
                if t == "tool_result":
                    if parts:
                        msgs.append({"role": "user", "content": parts}); parts = []
                    body = text_of(b.get("content"))
                    if b.get("is_error"):
                        body = "ERROR: " + body
                    msgs.append({"role": "tool", "tool_call_id": b["tool_use_id"], "content": body or "(no output)"})
                elif t == "text":
                    parts.append({"type": "text", "text": b.get("text", "")})
                elif t == "image" and (b.get("source") or {}).get("type") == "base64":
                    s = b["source"]
                    parts.append({"type": "image_url", "image_url": {"url": f"data:{s['media_type']};base64,{s['data']}"}})
            if parts:
                msgs.append({"role": "user", "content": parts if any(x["type"] != "text" for x in parts)
                             else "\n".join(x["text"] for x in parts)})
    out = {"model": a.model, "messages": msgs, "stream": True, "stream_options": {"include_usage": True},
           "max_tokens": min(int(req.get("max_tokens") or 4096), a.max_tokens_cap)}
    for k in ("temperature", "top_p"):
        if req.get(k) is not None:
            out[k] = req[k]
    if req.get("stop_sequences"):
        out["stop"] = req["stop_sequences"]
    if req.get("tools"):
        out["tools"] = [{"type": "function", "function": {"name": t["name"], "description": t.get("description", ""),
                                                         "parameters": t.get("input_schema") or {"type": "object"}}}
                        for t in req["tools"] if t.get("name")]
        tc = req.get("tool_choice") or {}
        if tc.get("type") == "any":
            out["tool_choice"] = "required"
        elif tc.get("type") == "tool":
            out["tool_choice"] = {"type": "function", "function": {"name": tc["name"]}}
        elif tc.get("type") == "none":
            out["tool_choice"] = "none"
    return out


STOP = {"stop": "end_turn", "length": "max_tokens", "tool_calls": "tool_use", "function_call": "tool_use"}


class Translator:
    """Turns OpenAI stream chunks into Anthropic stream events."""

    def __init__(self, model):
        self.events, self.idx, self.cur, self.tools = [], -1, None, {}
        self.blocks, self.stop, self.usage = [], "end_turn", {"input_tokens": 0, "output_tokens": 0}
        self.tool_started, self.dropped_reasoning, self.raw = False, 0, []
        self.ev("message_start", {"type": "message_start", "message": {
            "id": "msg_" + uuid.uuid4().hex[:24], "type": "message", "role": "assistant", "model": model,
            "content": [], "stop_reason": None, "stop_sequence": None, "usage": dict(self.usage)}})

    def ev(self, name, data):
        self.events.append((name, data))

    def close(self):
        if self.cur is None:
            return
        if self.cur[0] == "thinking":
            self.ev("content_block_delta", {"type": "content_block_delta", "index": self.idx,
                                            "delta": {"type": "signature_delta", "signature": "openai-proxy"}})
        self.ev("content_block_stop", {"type": "content_block_stop", "index": self.idx})
        self.cur = None

    def open(self, kind, key, block):
        self.close()
        self.idx += 1
        self.cur = (kind, key)
        self.blocks.append(dict(block))
        self.ev("content_block_start", {"type": "content_block_start", "index": self.idx, "content_block": block})

    def chunk(self, c):
        self.raw = (self.raw + [json.dumps(c)[:300]])[-6:]
        if c.get("usage"):
            u = c["usage"]
            self.usage = {"input_tokens": u.get("prompt_tokens", 0), "output_tokens": u.get("completion_tokens", 0)}
        for ch in c.get("choices") or []:
            d = ch.get("delta") or {}
            r = d.get("reasoning_content") or d.get("reasoning")
            if r and self.tool_started:
                # reasoning interleaved with a tool call's pieces would split the call into broken blocks
                self.dropped_reasoning += len(r)
                r = None
            if r:
                if not self.cur or self.cur[0] != "thinking":
                    self.open("thinking", None, {"type": "thinking", "thinking": "", "signature": ""})
                self.blocks[-1]["thinking"] += r
                self.ev("content_block_delta", {"type": "content_block_delta", "index": self.idx,
                                                "delta": {"type": "thinking_delta", "thinking": r}})
            if d.get("content"):
                if not self.cur or self.cur[0] != "text":
                    self.open("text", None, {"type": "text", "text": ""})
                self.blocks[-1]["text"] += d["content"]
                self.ev("content_block_delta", {"type": "content_block_delta", "index": self.idx,
                                                "delta": {"type": "text_delta", "text": d["content"]}})
            for tc in d.get("tool_calls") or []:
                self.tool_started = True
                key = tc.get("index", 0)
                fn = tc.get("function") or {}
                if not self.cur or self.cur != ("tool", key):
                    tid = tc.get("id") or "toolu_" + uuid.uuid4().hex[:24]
                    self.open("tool", key, {"type": "tool_use", "id": tid, "name": fn.get("name", ""), "input": {}})
                    self.tools[self.idx] = ""
                if fn.get("arguments"):
                    self.tools[self.idx] += fn["arguments"]
                    self.ev("content_block_delta", {"type": "content_block_delta", "index": self.idx,
                                                    "delta": {"type": "input_json_delta", "partial_json": fn["arguments"]}})
            if ch.get("finish_reason"):
                self.stop = STOP.get(ch["finish_reason"], "end_turn")

    def finish(self):
        self.close()
        if any(b["type"] == "tool_use" for b in self.blocks):
            self.stop = "tool_use"
        self.ev("message_delta", {"type": "message_delta", "delta": {"stop_reason": self.stop, "stop_sequence": None},
                                  "usage": {"output_tokens": self.usage["output_tokens"],
                                            "input_tokens": self.usage["input_tokens"]}})
        self.ev("message_stop", {"type": "message_stop"})

    def message(self):
        content = []
        for i, b in enumerate(self.blocks):
            if b["type"] == "tool_use":
                try:
                    b = dict(b, input=json.loads(self.tools.get(i) or "{}"))
                except ValueError:
                    b = dict(b, input={})
            content.append(b)
        content = [dict(b, signature="openai-proxy") if b["type"] == "thinking" else b for b in content]
        st = self.events[0][1]["message"]
        return dict(st, content=content, stop_reason=self.stop, usage=self.usage)


class H(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *args):
        pass

    def send_json(self, code, obj):
        body = json.dumps(obj).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def err(self, code, kind, msg):
        self.send_json(code, {"type": "error", "error": {"type": kind, "message": msg}})

    def do_GET(self):
        self.send_json(200, {"data": [{"id": a.model, "type": "model"}]})

    def do_HEAD(self):
        self.send_response(200); self.send_header("Content-Length", "0"); self.end_headers()

    def do_POST(self):
        n = int(self.headers.get("Content-Length") or 0)
        try:
            req = json.loads(self.rfile.read(n) or b"{}")
        except ValueError:
            return self.err(400, "invalid_request_error", "body is not JSON")
        path = self.path.split("?")[0]
        if path.endswith("/count_tokens"):
            return self.send_json(200, {"input_tokens": len(json.dumps(req)) // 4})
        if not path.endswith("/v1/messages"):
            return self.err(404, "not_found_error", f"proxy: {path} not supported")
        body = to_openai(req)
        stream = bool(req.get("stream"))
        info = f"msgs={len(body['messages'])} tools={len(body.get('tools') or [])} max_tokens={body['max_tokens']}"
        t0 = time.time()
        with SLOTS:
            waited = time.time() - t0
            r = urllib.request.Request(a.upstream.rstrip("/") + "/chat/completions", data=json.dumps(body).encode(),
                                       headers={"Content-Type": "application/json", "Accept": "text/event-stream",
                                                "Authorization": "Bearer proxy-injected"})
            try:
                resp = urllib.request.urlopen(r, timeout=1800)
            except urllib.error.HTTPError as e:
                detail = e.read()[:500].decode("utf-8", "replace")
                if e.code >= 500 and a.retryable:
                    log(f"{info} -> upstream {e.code}, returned 529 (client may retry): {detail}")
                    return self.err(529, "overloaded_error", f"upstream {e.code}: {detail}")
                code = 400 if e.code >= 500 else e.code
                kind = "rate_limit_error" if e.code == 429 else "api_error" if e.code >= 500 else "invalid_request_error"
                log(f"{info} -> upstream {e.code}, returned {code} (not retried): {detail}")
                return self.err(code, kind, f"upstream {e.code} (not retried on purpose): {detail}")
            except Exception as e:
                if a.retryable:
                    log(f"{info} -> error {e!r}, returned 529 (client may retry)")
                    return self.err(529, "overloaded_error", f"upstream request failed: {e!r}")
                log(f"{info} -> error {e!r} (not retried)")
                return self.err(400, "api_error", f"upstream request failed (not retried on purpose): {e!r}")
            tr = Translator(req.get("model") or a.model)
            sent = 0
            done = threading.Event()
            try:
                if stream:
                    self.send_response(200)
                    self.send_header("Content-Type", "text/event-stream")
                    self.send_header("Cache-Control", "no-cache")
                    self.send_header("Transfer-Encoding", "chunked")
                    self.end_headers()

                wlock, last = threading.Lock(), [time.time()]

                def write(b):
                    with wlock:
                        self.wfile.write(b"%x\r\n%s\r\n" % (len(b), b))
                        self.wfile.flush()
                        last[0] = time.time()

                def flush():
                    nonlocal sent
                    if not stream:
                        return
                    for name, data in tr.events[sent:]:
                        write(f"event: {name}\ndata: {json.dumps(data)}\n\n".encode())
                    sent = len(tr.events)

                def heartbeat():
                    # the upstream can go silent for minutes (a long tool call is sent in one piece at the end);
                    # Anthropic's API sends ping events, and clients treat a silent stream as dead
                    while not done.wait(5):
                        if time.time() - last[0] >= 10:
                            try:
                                write(b'event: ping\ndata: {"type": "ping"}\n\n')
                            except Exception:
                                return

                flush()
                if stream:
                    threading.Thread(target=heartbeat, daemon=True).start()
                with resp:
                    for raw in resp:
                        line = raw.decode("utf-8", "replace").strip()
                        if not line.startswith("data:"):
                            continue
                        data = line[5:].strip()
                        if data == "[DONE]":
                            break
                        try:
                            tr.chunk(json.loads(data))
                        except ValueError:
                            continue
                        flush()
                tr.finish()
                done.set()
                if stream:
                    flush()
                    with wlock:
                        self.wfile.write(b"0\r\n\r\n")
                        self.wfile.flush()
                else:
                    self.send_json(200, tr.message())
            except (BrokenPipeError, ConnectionResetError):
                done.set()
                log(f"{info} -> client went away; blocks so far {[b['type'] + ':' + str(b.get('name', '')) for b in tr.blocks]}; "
                    f"last upstream chunks: {tr.raw}")
                return
            except Exception as e:  # upstream cut the stream mid-way: end the message cleanly, never retry
                done.set()
                log(f"{info} -> stream broke: {e!r}")
                if stream:
                    try:
                        b = f"event: error\ndata: {json.dumps({'type': 'error', 'error': {'type': 'overloaded_error' if a.retryable else 'api_error', 'message': repr(e)}})}\n\n".encode()
                        self.wfile.write(b"%x\r\n%s\r\n0\r\n\r\n" % (len(b), b)); self.wfile.flush()
                    except Exception:
                        pass
                return
        if len([b for b in tr.blocks if b["type"] == "tool_use"]) > 1 or tr.dropped_reasoning:
            log(f"{info} note: blocks {[b['type'] + ':' + str(b.get('name', '')) for b in tr.blocks]}, "
                f"reasoning after tool start dropped: {tr.dropped_reasoning} chars")
        log(f"{info} -> 200 in={tr.usage['input_tokens']} out={tr.usage['output_tokens']} stop={tr.stop} "
            f"waited {waited:.0f}s took {time.time() - t0:.0f}s")


class S(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True
    allow_reuse_address = True


if __name__ == "__main__":
    log(f"proxy on 127.0.0.1:{a.port} -> {a.upstream} model {a.model}, {a.parallel} at once")
    S(("127.0.0.1", a.port), H).serve_forever()
