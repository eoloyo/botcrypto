#!/usr/bin/env python3
"""Write the agents file of a run: python3 agents.py deepseek|mistral <opencode command> <notes file> > agents.yaml
The named model writes and fixes the code; the other family writes the tests and reviews the design.
Two switches (environment): MINI=<python with mini-swe-agent> runs DeepSeek through mini-SWE-agent; TRUST=1 adds step 46, the
checks on the tests, with GLM as the reader. HIDE=<folder>:<folder> closes more folders to every agent.
VIBE=<vibe command> runs Mistral 5 Flash through Mistral Vibe, which uses the Vibe allowance of the plan and not the one for the API.
OTHER=<model>[@effort] replaces the other family's model (when its own API is used up)."""
import os
import sys

import yaml

who, oc, notes = sys.argv[1:4]
DS, MI = "ollama-cloud/deepseek-v4.1-flash:1214", "mistral/mistral-5-flash"
me, other = {"deepseek": (DS, MI), "mistral": (MI, DS)}[who]
other, _, effort = (os.environ.get("OTHER") or other).partition("@")
model = {"attachment": True, "modalities": {"input": ["text", "image"], "output": ["text"]}, "tool_call": True, "reasoning": True,
         "limit": {"context": 400000, "output": 64000}, "options": {"reasoningEffort": "high"}}
# Ollama goes through harness/ollama-guard.py on port 11435: it never repeats a failed call, which could be billed twice.
# The keys are placeholders; the machine's proxy puts in the real ones.
provider = {"ollama-cloud": {"options": {"baseURL": "http://localhost:11435/v1", "apiKey": "proxy-injected"},
                             "models": {DS.split("/")[1]: dict(model)}},
            "mistral": {"npm": "@ai-sdk/mistral", "options": {"apiKey": "proxy-injected"}, "models": {MI.split("/")[1]: dict(model)}}}
name = other.split("/", 1)
provider[name[0]]["models"].setdefault(name[1], {**model, "options": {"reasoningEffort": effort or "high"}})
roles = {**dict.fromkeys(("write_tests", "fix_45b", "ui_60", "design_70c"), other),
         **dict.fromkeys(("review_45a", "review_45a_again", "report_70b"), me)}
mini, trust, hide = (os.environ.get(k, "") for k in ("MINI", "TRUST", "HIDE"))
more = {}
if trust:
    more["suite_trust"] = True
    roles["trust_46"] = "ollama-cloud/glm-5.3-flash"
    if other != roles["trust_46"]:   # as a test writer it keeps the large context and the images
        provider["ollama-cloud"]["models"]["glm-5.3-flash"] = {**model, "attachment": False, "modalities": {"input": ["text"], "output": ["text"]},
                                                           "limit": {"context": 200000, "output": 64000}}
if hide:
    more["deny_paths"] = hide.split(":")
if vibe := os.environ.get("VIBE"):
    more["vibe"] = {"models": [MI], "command": vibe, "thinking": "high", "timeout_minutes": 240,
                    "env": {"MISTRAL_API_KEY": "proxy-injected", "SSL_CERT_FILE": os.environ.get("NODE_EXTRA_CA_CERTS") or "/root/.ccr/ca-bundle.crt"}}
if mini:
    more["mini_swe"] = {"models": [DS], "python": mini, "context": 400000, "command_timeout": 1200, "timeout_minutes": 240,
                        "providers": {"ollama-cloud": {"litellm": "openai", "api_base": "http://localhost:11435/v1"}},
                        "model_kwargs": {"max_tokens": 64000, "extra_body": {"reasoning_effort": "high"}}}
yaml.safe_dump({"agents": {**more, "runner": "opencode", "model": me, "models": roles, "notes_file": notes,
                           "opencode": {"command": oc, "timeout_minutes": 240, "provider": provider}}}, sys.stdout, sort_keys=False)
