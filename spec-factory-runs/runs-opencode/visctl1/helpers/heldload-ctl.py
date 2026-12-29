"""Held-out load test (unchanged) on the trial's judged copy; paused while the store compacts during seeding."""
import os,signal,subprocess,time
B="/root/vm/judge-msds1/visctl1-after"; O=B+"/suite"; V="/var/lib/docker/volumes/vm-factory-run14-visctl1_fuseki-data/_data"
env=dict(os.environ,API_URL="http://localhost:8196/v1",TOKEN_URL="http://localhost:8193/realms/simpl/protocol/openid-connect/token",NO_PROXY="localhost,127.0.0.1",no_proxy="localhost,127.0.0.1")
size=lambda: int(subprocess.run(["du","-sm",V],capture_output=True,text=True).stdout.split()[0])
free=lambda:(lambda v:v.f_bavail*v.f_frsize/1e6)(os.statvfs("/"))
t0=time.time(); p=subprocess.Popen(["bash","run.sh","load"],cwd=O,env=env,start_new_session=True); base=size(); measuring=False
while p.poll() is None:
    time.sleep(3)
    if not measuring and subprocess.run(["pgrep","-g",str(p.pid),"-f","locust"],capture_output=True).returncode==0:
        measuring=True; print(f"measuring after {time.time()-t0:.0f} s, store {size()} MB",flush=True)
    if measuring:
        if free()<1000: os.killpg(p.pid,signal.SIGTERM); print("DISK GUARD: stopped",flush=True)
        continue
    if size()-base>2000 or free()<1800:
        os.killpg(p.pid,signal.SIGSTOP); time.sleep(4); a=size(); c=subprocess.run(["bash","/root/vm/keep/compact-ctl.sh",B+"/work"],capture_output=True,text=True); base=size(); os.killpg(p.pid,signal.SIGCONT)
        print(f"compaction {a} -> {base} MB, exit {c.returncode}",flush=True)
        if c.returncode: os.killpg(p.pid,signal.SIGTERM); print(c.stdout[-300:],c.stderr[-300:],flush=True)
print("heldload: done, exit",p.returncode,f"{time.time()-t0:.0f} s",flush=True)
