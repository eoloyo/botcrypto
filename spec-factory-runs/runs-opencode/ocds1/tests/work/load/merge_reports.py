import json

from common import REPORTS


def main():
    throughput = json.loads((REPORTS / "load-throughput.json").read_text())
    five_mb = json.loads((REPORTS / "load-five-mb.json").read_text())
    operations = dict(throughput["operations"])
    operations.update(five_mb["operations"])
    verdict = "met" if throughput["verdict"] == "met" and five_mb["verdict"] == "met" else "not_met"
    report = {
        "verdict": verdict,
        "throughput": throughput["throughput"],
        "operations": operations,
        "modes": {
            "throughput": {
                "duration_seconds": throughput["duration_seconds"],
                "verdict": throughput["verdict"],
            },
            "five_mb": {
                "duration_seconds": five_mb["duration_seconds"],
                "verdict": five_mb["verdict"],
            },
        },
    }
    (REPORTS / "load.json").write_text(json.dumps(report, indent=2) + "\n")
    print("Load verdict: " + verdict)


if __name__ == "__main__":
    main()
