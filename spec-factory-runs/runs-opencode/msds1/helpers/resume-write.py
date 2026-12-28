"""The disk guard stopped the run while the code writer worked. Let it finish in its own session, then go on with --from review."""
import sys,json,glob,time,pathlib
sys.path.insert(0,"/root/vm/sail2/pipeline"); import run as R
r=R.Run("vocabulary-manager","msds1",False,"/root/vm/agents-msds1.yaml"); R.hold_run_lock(r.dir); r.seal_engine()
f=glob.glob(str(r.dir/"opencode/mini-swe-agent/*.json")); assert len(f)==1 and r.state()["steps"]["write"]["write_tests"]["is_error"] is False
sid=pathlib.Path(f[0]).stem; r.rl.step="write"
r.rl.event("note",step="write",what="the disk guard stopped the run at 00:51 UTC (Docker build leftovers); the code writer goes on in the same session")
msg=("The machine ran out of disk space and your work was stopped; nothing of yours was lost. Old Docker build layers are removed now, "
     "by itself from here on. Go on where you were and finish the task of the brief, with the final answer it asks for. Keep the machine's disk in mind: do not pull more base images than you need.")
text,rec=r.agent("write","write_code",msg,[r.dir/"build"],resume=sid)
u=dict.fromkeys(rec["usage"],0); ts=[]; n=0
for m in json.load(open(f[0]))["messages"]:
    ex=m.get("extra") or {}
    for x in (ex.get("response"),((ex.get("compaction") or {}).get("response") or {}).get("extra",{}).get("response")):
        g=x.get("usage") if isinstance(x,dict) else None
        if g:
            n+=1; c=(g.get("prompt_tokens_details") or {}).get("cached_tokens") or 0
            u["input_tokens"]+=g["prompt_tokens"]-c; u["cache_read_input_tokens"]+=c; u["output_tokens"]+=g["completion_tokens"]
            u["reasoning_tokens"]+=(g.get("completion_tokens_details") or {}).get("reasoning_tokens") or 0
start=time.mktime(time.strptime(r.state()["steps"]["write"]["start"],"%Y-%m-%dT%H:%M:%S"))
r.mark("write",write_code={**rec,"usage":u,"turns":n,"seconds_last_part":rec["seconds"],"seconds":round(time.time()-start),"note":"stopped once by the disk guard and resumed in the same session; usage and turns are of both parts"})
r.mark("write",status="done",end=R.now(),seconds=round(time.time()-start),note="finished by resume-write.py after the disk guard")
print("write: done after the resume",flush=True)
