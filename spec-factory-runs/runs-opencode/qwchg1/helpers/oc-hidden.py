#!/usr/bin/env python3
"""OpenCode in a mount namespace of its own (needs root): every folder the run denies is empty for the model and all it starts,
as the factory does for Vibe. The denied list is read from the settings the factory gives OpenCode; EXTRA_HIDE adds folders.
The agent's own session folder stays open, because OpenCode works in it. The engine is read only."""
import json, os, shlex, sys
from pathlib import Path
OC = "/root/vm/oc/node_modules/.bin/opencode"
if "run" not in sys.argv[1:2]:
    os.execv(OC, [OC, *sys.argv[1:]])
rules = json.loads(os.environ["OPENCODE_CONFIG_CONTENT"])["permission"]["external_directory"]
own = Path(os.environ["OPENCODE_DB"]).parent.resolve()
hide = [p for p, v in rules.items() if v == "deny" and not p.endswith("/*")] + os.environ.get("EXTRA_HIDE", "").split(":")
hide = [p for p in dict.fromkeys(hide) if p and Path(p).exists() and Path(p).resolve() != own]
q = shlex.quote
sh = [f"mount -t tmpfs none {q(p)}" if Path(p).is_dir() else f"mount --bind /dev/null {q(p)}" for p in hide
      if not any(Path(o) in Path(p).parents for o in hide if Path(o).is_dir())]
sh += ["mount --rbind /root/vm/sail2 /root/vm/sail2", "mount -o remount,bind,ro /root/vm/sail2", f"cd {q(os.getcwd())}",
       "exec " + " ".join(map(q, [OC, *sys.argv[1:]]))]
os.execvp("unshare", ["unshare", "-m", "-p", "--fork", "--kill-child", "--mount-proc", "--propagation", "private", "sh", "-c", " && ".join(sh)])
