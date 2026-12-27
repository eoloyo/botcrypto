"""Seed the sealed suite's own load data (unchanged script and amounts). When the store has grown by 2.5 GB the seed
process is paused, Fuseki's own compaction runs, and the seed goes on. Then the engine runs the load step."""
import os,signal,subprocess,sys,time
sys.path.insert(0,"/root/vm/sail/pipeline"); import run as R
r=R.Run("vocabulary-manager","ocds1",False,"/root/vm/agents-ocds1.yaml"); R.hold_run_lock(r.dir)
r.seal_engine(); r.check_seal("load"); r.rl.step="load"
why="the load seed fills a 70 GB disk without store maintenance (about 4 MB per version, append-only TDB2; first attempt stopped on a full disk); seeded with pauses for Fuseki's own compaction, same script and amounts"
r.rl.event("note",step="load",what=why)
w=r.dir/"tests/work"; env={**r.base_env(),**{k:str(v) for k,v in ((r.prof.get("tests") or {}).get("environment") or {}).items()}}
env.setdefault("API_URL","http://127.0.0.1:18196/v1"); env.setdefault("TOKEN_URL","http://127.0.0.1:18193/realms/simpl/protocol/openid-connect/token"); env.setdefault("TOKEN_CLIENT","vocabulary-tests")
print("seed env",{k:v for k,v in env.items() if k in("API_URL","TOKEN_URL","TOKEN_CLIENT") or k.startswith("LOAD_")},flush=True)
st=lambda a: subprocess.run(["bash","/root/vm/store.sh",a],capture_output=True,text=True)
size=lambda: int(st("size").stdout or 0)
t0=time.time(); grown=0; n=0; base=size()
p=subprocess.Popen([str(w/".venv/bin/python"),str(w/"load/seed.py")],cwd=w,env=env)
def compact():
    global n,grown,base
    os.kill(p.pid,signal.SIGSTOP); time.sleep(4); a=size(); t=time.time(); c=st("compact"); b=size(); os.kill(p.pid,signal.SIGCONT)
    n+=1; grown+=a-base; base=b; print(f"  compaction {n}: {a} -> {b} MB in {time.time()-t:.0f} s, {time.time()-t0:.0f} s since start {'' if c.returncode==0 else 'FAILED '+c.stdout[-200:]+c.stderr[-200:]}",flush=True)
    if c.returncode: p.kill(); sys.exit("seed-load: compaction failed")
while p.poll() is None:
    time.sleep(3); v=os.statvfs("/"); free=v.f_bavail*v.f_frsize/1e6
    if size()-base>2500 or free<1800: compact()
grown+=size()-base
print(f"seed-load: seed exit {p.returncode}, {time.time()-t0:.0f} s, {n} compactions, written about {grown} MB, store now {size()} MB",flush=True)
r.rl.event("note",step="load",what=f"seed exit {p.returncode}, {time.time()-t0:.0f} s, {n} compactions, about {grown} MB written, store {size()} MB before the measurement")
sys.exit(p.returncode)
