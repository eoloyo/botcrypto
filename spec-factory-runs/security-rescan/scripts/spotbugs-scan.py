#!/usr/bin/env python3
"""SpotBugs + FindSecBugs on a build's Java backend (judge side; the writer never sees it).
Copies the backend (pom + src) to a scratch folder, compiles it with Maven (tests skipped) and runs
spotbugs-maven-plugin with the FindSecBugs plugin at effort Max, threshold Low. The build folder is not touched.
Writes RUN/security/spotbugs.xml and adds a "spotbugs" section to RUN/judge-security.json.
Usage: spotbugs-scan.py RUN [RUN...]"""
import json, shutil, subprocess, sys, collections, tempfile, xml.etree.ElementTree as ET
from pathlib import Path

RUNS = Path.home() / "src/spec-factory-runs"
FSB = Path.home() / ".cache/sec-tools/findsecbugs-plugin-1.14.0.jar"
SB = "com.github.spotbugs:spotbugs-maven-plugin:4.10.5.0:spotbugs"
SKIP = {"node_modules", "repository", "target", ".venv", "dist"}


def scan(run):
    R = RUNS / f"simpl-open-vocabulary-manager-{run}"
    W = R / "build/work"
    src = W / "backend" if (W / "backend/pom.xml").exists() else W
    res = {"backend": str(src.relative_to(W)) or "."}
    with tempfile.TemporaryDirectory(dir="/tmp/claude-0") as t:
        dst = Path(t) / "backend"
        shutil.copytree(src, dst, ignore=lambda d, names: [n for n in names if n in SKIP or (Path(d) == src and n in {"ui", "proxy", "store", "realm", "docs", "backups"})])
        cmd = ["mvn", "-B", "-q", "-DskipTests", "-Dcheckstyle.skip", "-Denforcer.skip", "-Djacoco.skip", "-Dspotless.check.skip",
               "compile", SB, f"-Dspotbugs.pluginList={FSB}", "-Dspotbugs.effort=Max", "-Dspotbugs.threshold=Low",
               "-Dspotbugs.xmlOutput=true", "-Dspotbugs.failOnError=false"]
        p = subprocess.run(cmd, cwd=dst, capture_output=True, text=True, timeout=3600)
        x = dst / "target/spotbugsXml.xml"
        if not x.exists():
            res["error"] = (p.stdout + p.stderr)[-2500:]
        else:
            (R / "security").mkdir(exist_ok=True)
            shutil.copy(x, R / "security/spotbugs.xml")
            root = ET.parse(x).getroot()
            bugs = root.findall("BugInstance")
            # rank 1-4 scariest, 5-9 scary, 10-14 troubling, 15-20 of concern (SpotBugs)
            band = lambda r: "scariest" if r <= 4 else "scary" if r <= 9 else "troubling" if r <= 14 else "concern"
            sec = [b for b in bugs if b.get("category") == "SECURITY"]
            res["classes"] = int(root.find("FindBugsSummary").get("total_classes", 0))
            res["all"] = dict(collections.Counter(b.get("category") for b in bugs))
            res["security_by_rank"] = dict(collections.Counter(band(int(b.get("rank"))) for b in sec))
            res["security_by_type"] = collections.Counter(b.get("type") for b in sec).most_common()
            res["security_items"] = [[b.get("type"), int(b.get("rank")), b.find("Class").get("classname"),
                                      (b.find("SourceLine").get("start") if b.find("SourceLine") is not None else "")] for b in sec]
    f = R / "judge-security.json"
    d = json.loads(f.read_text()) if f.exists() else {"run": run}
    d["spotbugs"] = res
    f.write_text(json.dumps(d, indent=1))
    print(run, res.get("classes"), "classes; security", res.get("security_by_rank"), "all", res.get("all"),
          ("ERROR " + res["error"][-300:]) if "error" in res else "", flush=True)


if __name__ == "__main__":
    for run in sys.argv[1:]:
        scan(run)
