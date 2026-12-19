#!/usr/bin/env python3
"""User, 19 Dec 2026: "on ollama we might not get the latest deep seek v4 flash version until 7 January. Double check
before a run". Run right before dsflash1214 starts. Exit 0 only if Ollama cloud really serves the 14 Dec snapshot:
1. /api/tags lists deepseek-v4.1-flash:1214, modified 2026-12-14;
2. /api/show for that tag names it as its own parent (not an alias of the bare name, which is the 17 Oct build);
3. a streamed chat of a few tokens to that tag answers 200 and names the tag as the model (no retry, streaming only).
Prints one line per check."""
import json, sys, urllib.request
H = "https://ollama.com"; TAG = "deepseek-v4.1-flash:1214"
def req(path, body=None, stream=False):
    r = urllib.request.Request(H + path, data=json.dumps(body).encode() if body else None,
                               headers={"Content-Type": "application/json"}, method="POST" if body else "GET")
    return urllib.request.urlopen(r, timeout=120)
ok = True
try:
    tags = {m["name"]: m.get("modified_at", "") for m in json.load(req("/api/tags"))["models"]}
    m = tags.get(TAG, ""); c1 = m.startswith("2026-12-14"); print(f"tags: {TAG} modified {m or 'MISSING'} -> {'ok' if c1 else 'FAIL'}")
    print(f"tags: bare deepseek-v4.1-flash modified {tags.get('deepseek-v4.1-flash', 'missing')} (not used)")
    ok &= c1
    s = json.load(req("/api/show", {"model": TAG})); p = (s.get("details") or {}).get("parent_model")
    c2 = p == TAG and str(s.get("modified_at", "")).startswith("2026-12-14"); print(f"show: parent {p}, modified {s.get('modified_at')} -> {'ok' if c2 else 'FAIL'}")
    ok &= c2
    if ok:
        r = req("/api/chat", {"model": TAG, "stream": True, "think": False, "options": {"num_predict": 8},
                              "messages": [{"role": "user", "content": "Reply with the word ok."}]})
        names, text = set(), ""
        for line in r:
            if not line.strip(): continue
            j = json.loads(line); names.add(j.get("model")); text += (j.get("message") or {}).get("content", "")
            if j.get("done"): break
        c3 = r.status == 200 and names == {TAG}; print(f"chat: status {r.status}, model {sorted(map(str, names))}, said {text.strip()[:30]!r} -> {'ok' if c3 else 'FAIL'}")
        ok &= c3
except Exception as e:
    print(f"check failed: {e}"); ok = False
sys.exit(0 if ok else 1)
