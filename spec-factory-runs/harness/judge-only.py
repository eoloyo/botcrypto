#!/usr/bin/env python3
"""judge-only.py RUN: judge a build written elsewhere (the parallel session, 19 Dec) exactly as factory-queue does after
its write step: run-14 suite, security scans, traceability, per-decision mutation. Holds the Docker lock and pauses
other agents while the stack runs, like the queue."""
import importlib.util, json, signal, sys
sp = importlib.util.spec_from_file_location("Q", "/root/bin/factory-queue.py"); Q = importlib.util.module_from_spec(sp)
sys.argv = [sys.argv[0]] + sys.argv[1:]; run = sys.argv[1]; sys.argv = sys.argv[:1]
sp.loader.exec_module(Q)
with Q.docker_lock():
    Q.pause_other_agents(run, signal.SIGSTOP)
    try: Q.stack_down(); res = Q.judge(run); Q.stack_down()
    finally: Q.pause_other_agents(run, signal.SIGCONT)
st = Q.state(); st[run] = {"judged": True, "write_ended": "parallel session", "result": res}; Q.save(st)
print(json.dumps({k: res.get(k) for k in ("api", "store-down", "ui")}))
