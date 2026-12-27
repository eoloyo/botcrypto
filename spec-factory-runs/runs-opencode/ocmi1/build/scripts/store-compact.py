#!/usr/bin/env python3
import argparse
from datetime import datetime, timedelta, timezone
import json
import os
from pathlib import Path
import subprocess
import sys

import fuseki


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--target", default=os.environ.get("BACKUP_TARGET"))
    args = parser.parse_args()
    if not args.target:
        parser.error("--target or BACKUP_TARGET is required")
    subprocess.run(
        [sys.executable, str(Path(__file__).with_name("store-backup.py")), "--target", args.target],
        check=True,
    )
    cutoff = (datetime.now(timezone.utc) - timedelta(hours=1)).strftime("%Y-%m-%dT%H:%M:%SZ")
    cleanup = (
        "PREFIX vm: <urn:vm:> "
        "DELETE { ?resource vm:writeReceipt ?receipt } WHERE { "
        "?resource vm:writeReceipt ?receipt ; vm:creationDate ?date . "
        f'FILTER(STR(?date) < "{cutoff}") }} ; '
        "DELETE { ?guard ?predicate ?object } WHERE { "
        "?guard a vm:WriteReceipt ; vm:creationDate ?date ; ?predicate ?object . "
        f'FILTER(STR(?date) < "{cutoff}") }}'
    )
    fuseki.post("/vocabulary/update", cleanup, "application/sparql-update")
    task = fuseki.wait_task(fuseki.post("/$/compact/vocabulary?deleteOld=true"))
    print(json.dumps({"compacted": "vocabulary", "deleteOld": True, "receiptCutoff": cutoff, "task": task}))


if __name__ == "__main__":
    main()
