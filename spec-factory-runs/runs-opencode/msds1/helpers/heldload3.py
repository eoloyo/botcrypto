"""Held-out load test (run-14 suite, unchanged) on msds1. While it seeds, it is paused for the store's own compaction."""
import os,signal,subprocess,time
O="/root/vm/judge-msds1/after-fix/suite"; env=dict(os.environ,API_URL="http://localhost:8196/v1",TOKEN_URL="http://localhost:8193/realms/simpl/protocol/openid-connect/token",NO_PROXY="localhost,127.0.0.1",no_proxy="localhost,127.0.0.1")
st=lambda a: subprocess.run(["bash","/root/vm/store3.sh",a],capture_output=True,text=True)
size=lambda: int(st("size").stdout or 0)
free=lambda:(lambda v:v.f_bavail*v.f_frsize/1e6)(os.statvfs("/"))
t0=time.time(); p=subprocess.Popen(["bash","run.sh","load"],cwd=O,env=env,start_new_session=True); n=0; base=size(); print("start",base,"MB",flush=True); measuring=False
while p.poll() is None:
    time.sleep(3)
    if not measuring and subprocess.run(["pgrep","-g",str(p.pid),"-f","locust"],capture_output=True).returncode==0:
        measuring=True; print(f"measuring starts after {time.time()-t0:.0f} s, store {size()} MB, free {free():.0f} MB",flush=True)
    if measuring:
        if free()<1000: os.killpg(p.pid,signal.SIGTERM); print("DISK GUARD: stopped",flush=True)
        continue
    if size()-base>2000 or free()<1800:
        os.killpg(p.pid,signal.SIGSTOP); time.sleep(4); a=size(); c=st("compact"); base=size(); n+=1; os.killpg(p.pid,signal.SIGCONT)
        print(f"compaction {n}: {a} -> {base} MB, exit {c.returncode}, {time.time()-t0:.0f} s",flush=True)
        if c.returncode: os.killpg(p.pid,signal.SIGTERM)
print("heldload: done, exit",p.returncode,f"{time.time()-t0:.0f} s",flush=True)
