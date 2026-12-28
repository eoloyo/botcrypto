import json
import os
import subprocess
import sys
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
REPORTS = ROOT / "reports"


def run_profile(profile, report_name, extra_env=None):
    env = os.environ.copy()
    env["LOAD_PROFILE"] = profile
    env["LOAD_REPORT"] = str(REPORTS / report_name)
    if extra_env:
        env.update(extra_env)
    report_path = REPORTS / report_name
    report_path.unlink(missing_ok=True)
    command = [
        sys.executable,
        "-m",
        "locust",
        "-f",
        str(ROOT / "load" / "locustfile.py"),
        "--headless",
        "--only-summary",
        "--spawn-rate",
        "20",
        "--loglevel",
        "WARNING",
    ]
    result = subprocess.run(command, cwd=ROOT, env=env)
    if result.returncode != 0:
        raise RuntimeError(f"Locust {profile} exited with {result.returncode}")
    report = json.loads(report_path.read_text())
    assert report["operations"], f"No operations in {report_path}"
    return report


def main():
    REPORTS.mkdir(parents=True, exist_ok=True)
    (REPORTS / "load.json").unlink(missing_ok=True)
    throughput = run_profile("throughput", "load-throughput.json")
    large = run_profile("large", "load-large.json", {"LOAD_SEED_VOCABULARIES": "0", "LOAD_SEED_VERSIONS": "1"})
    operations = {}
    operations.update(throughput["operations"])
    operations.update(large["operations"])
    combined = {
        "profiles": {
            "throughput": {key: value for key, value in throughput.items() if key != "operations"},
            "large": {key: value for key, value in large.items() if key != "operations"},
        },
        "operations": operations,
        "targets_met": throughput["targets_met"] and large["targets_met"],
    }
    destination = REPORTS / "load.json"
    destination.write_text(json.dumps(combined, indent=2, sort_keys=True) + "\n")
    print(f"Load report written to {destination}; targets_met={combined['targets_met']}")
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception as error:
        print(f"Load run failed: {error}", file=sys.stderr)
        sys.exit(1)
