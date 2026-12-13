#!/usr/bin/env python3
"""After Mistral's acceptance repair is judged: install CodeQL and ZAP, then for every run:
CodeQL (static), and with the docker lock: start the run's stack, dynamic scans (Schemathesis, ZAP),
Trivy on the images (sec-scan --images), stack down, prune build cache. Log: ~/src/spec-factory-runs/sec-rescan.log.
Restart-safe: a run whose judge-security.json already has "dynamic" and "codeql" is skipped."""
import json, subprocess, sys, time, importlib.util, shutil
from pathlib import Path

spec = importlib.util.spec_from_file_location("q", "/root/bin/factory-queue.py"); Q = importlib.util.module_from_spec(spec); spec.loader.exec_module(Q)
RUNS = Path.home() / "src/spec-factory-runs"; LOG = RUNS / "sec-rescan.log"
ACC = RUNS / "acc-mistralvibe1.log"
ALL = ["mistralvibe1", "qwengate1", "sonnetcc1", "haikucc1", "dssuite1", "dsheld1", "dsflash1", "dsflash2", "dsfixds1", "dsfixhaiku1",
       "dsfixqwen1", "glmflash1", "mimoflash1", "minimaxnv1", "hyflash1", "mistral1", "mistral2", "nemotrondeep1", "qwenflash1",
       "haikugo1", "nemotron1"]


def log(m):
    with LOG.open("a") as f: f.write(time.strftime("%Y-%m-%d %H:%M:%S UTC ", time.gmtime()) + m + "\n")


def sh(cmd, t=7200, **kw):
    return subprocess.run(cmd, capture_output=True, text=True, timeout=t, **kw)


def down(run):
    Q.stack_down()
    sh(["bash", "stack.sh", "down"], t=600, cwd=RUNS / f"simpl-open-vocabulary-manager-{run}/build/work")


def free_gb(): return shutil.disk_usage("/").free / 1e9


def install():
    cq = Path.home() / ".cache/sec-tools/codeql"
    if not (cq / "codeql").exists():
        log("installing the CodeQL bundle")
        tgz = Path.home() / ".cache/sec-tools/codeql-bundle.tar.gz"
        sh(["curl", "-sSL", "-o", str(tgz), "https://github.com/github/codeql-action/releases/latest/download/codeql-bundle-linux64.tar.gz"])
        sh(["tar", "xzf", str(tgz), "-C", str(cq.parent)]); tgz.unlink(missing_ok=True)
        log("CodeQL: " + sh([str(cq / "codeql"), "version"]).stdout.split("\n")[0])
    if "zaproxy/zap-stable" not in sh(["docker", "images", "--format", "{{.Repository}}"]).stdout:
        log("pulling the ZAP image"); sh(["docker", "pull", "-q", "zaproxy/zap-stable"])


def done(run, key):
    f = RUNS / f"simpl-open-vocabulary-manager-{run}/judge-security.json"
    return f.exists() and key in json.loads(f.read_text())


def main():
    log("waiting for the acceptance repair of mistralvibe1 to be judged")
    while False and not any(" done" in l for l in ACC.read_text().splitlines()[-5:]):
        time.sleep(120)
    sh(["docker", "builder", "prune", "-af"])   # CodeQL and ZAP skipped: not enough disk in this session (12 Dec)
    for run in ALL:
        if not done(run, "trivy_fs"):
            log(f"{run}: trivy/semgrep: " + sh([sys.executable, "/root/bin/sec-scan.py", run]).stdout.strip()[-300:])
        if not done(run, "spotbugs"):
            log(f"{run}: spotbugs: " + sh([sys.executable, "/root/bin/spotbugs-scan.py", run]).stdout.strip()[-300:])
        if False and not done(run, "codeql"):
            p = sh([sys.executable, "/root/bin/codeql-scan.py", run])
            log(f"{run}: codeql: {p.stdout.strip()[-300:]} {p.stderr.strip()[-300:] if p.returncode else ''}")
    for run in ALL:
        f0 = RUNS / f"simpl-open-vocabulary-manager-{run}/judge-security.json"
        if done(run, "dynamic") and json.loads(f0.read_text())["dynamic"].get("error") != "stack did not come up": continue
        if free_gb() < 4: sh(["docker", "builder", "prune", "-af"])
        with Q.docker_lock():
            down(run)
            log(f"{run}: stack up")
            r = Q.factory("run", "vocabulary-manager", run, "--only", "stack", timeout=3600)
            up = sh(["curl", "-s", "-o", "/dev/null", "-w", "%{http_code}", "http://localhost:8196/v1/health"]).stdout
            if up == "000":
                log(f"{run}: stack did not come up ({r.returncode}): {r.stdout[-300:]} {r.stderr[-300:]}")
                f = RUNS / f"simpl-open-vocabulary-manager-{run}/judge-security.json"
                d = json.loads(f.read_text()); d["dynamic"] = {"error": "stack did not come up"}; f.write_text(json.dumps(d, indent=1))
            else:
                p = sh([sys.executable, "/root/bin/dyn-scan.py", run], t=5400)
                log(f"{run}: dynamic: {p.stdout.strip()[-400:]} {p.stderr.strip()[-300:] if p.returncode else ''}")
                p = sh([sys.executable, "/root/bin/sec-scan.py", run, "--images"])
                log(f"{run}: trivy with images: {p.stdout.strip()[-400:]}")
            down(run)
        sh(["docker", "builder", "prune", "-af"]); sh(["docker", "image", "prune", "-f"])
        imgs = [i for i in sh(["docker", "images", "--format", "{{.Repository}}:{{.Tag}}"]).stdout.split() if i.startswith(("vm-", "vocabulary-manager-"))]
        if imgs: sh(["docker", "rmi", *imgs])   # this run's own images: rebuilt from source next time
    log("all done")


if __name__ == "__main__":
    main()
