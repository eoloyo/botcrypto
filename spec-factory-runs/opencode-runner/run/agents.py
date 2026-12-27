#!/usr/bin/env python3
"""Write the agents file of a run: python3 agents.py deepseek|mistral <opencode command> <notes file> > agents.yaml
The named model writes and fixes the code; the other family writes the tests and reviews the design."""
import sys

import yaml

who, oc, notes = sys.argv[1:4]
DS, MI = "ollama-cloud/deepseek-v4.1-flash:1214", "mistral/mistral-5-flash"
me, other = {"deepseek": (DS, MI), "mistral": (MI, DS)}[who]
model = {"attachment": True, "modalities": {"input": ["text", "image"], "output": ["text"]}, "tool_call": True, "reasoning": True,
         "limit": {"context": 400000, "output": 64000}, "options": {"reasoningEffort": "high"}}
# Ollama goes through harness/ollama-guard.py on port 11435: it never repeats a failed call, which could be billed twice.
# The keys are placeholders; the machine's proxy puts in the real ones.
provider = {"ollama-cloud": {"options": {"baseURL": "http://localhost:11435/v1", "apiKey": "proxy-injected"},
                             "models": {DS.split("/")[1]: dict(model)}},
            "mistral": {"npm": "@ai-sdk/mistral", "options": {"apiKey": "proxy-injected"}, "models": {MI.split("/")[1]: dict(model)}}}
roles = {**dict.fromkeys(("write_tests", "fix_45b", "ui_60", "design_70c"), other),
         **dict.fromkeys(("review_45a", "review_45a_again", "report_70b"), me)}
yaml.safe_dump({"agents": {"runner": "opencode", "model": me, "models": roles, "notes_file": notes,
                           "opencode": {"command": oc, "timeout_minutes": 240, "provider": provider}}}, sys.stdout, sort_keys=False)
