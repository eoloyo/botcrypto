#!/bin/bash
# the OpenCode month while Qwen works, once a minute. Used up: stop Qwen, because OpenCode would wait for days.
while kill -0 $1 2>/dev/null; do u=$(curl -s -m 20 https://opencode.ai/inference/go/v1/usage)
  echo "$(date -u +%T) $(echo "$u" | python3 -c 'import json,sys;u=json.load(sys.stdin)["usage"];print(*(f"{k} {v["percent"]}% {v["status"]}" for k,v in u.items()))' 2>/dev/null)"
  echo "$u" | grep -q '"monthly":{"status":"rate-limited"' && { echo "month used up: Qwen stopped"; pkill -f 'oc/node_modules.*opencode-go/qwen3.8-flash'; break; }
  sleep 60; done
