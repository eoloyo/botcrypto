#!/usr/bin/env python3
import argparse
from datetime import datetime, timezone
import gzip
import hashlib
import json
import os
from pathlib import Path
import shutil
import tempfile
import time

import fuseki


def digest(path):
    value = hashlib.sha256()
    with path.open("rb") as source:
        for block in iter(lambda: source.read(1024 * 1024), b""):
            value.update(block)
    return value.hexdigest()


def quad_count(path):
    with gzip.open(path, "rt", encoding="utf-8") as source:
        return sum(1 for line in source if line.strip())


def backup(target):
    target.mkdir(parents=True, exist_ok=True)
    before = set(json.loads(fuseki.get("/$/backups-list"))["backups"])
    time.sleep(1.1)
    fuseki.wait_task(fuseki.post("/$/backup/vocabulary"))
    after = set(json.loads(fuseki.get("/$/backups-list"))["backups"])
    created = sorted(after - before)
    if not created:
        raise RuntimeError("Fuseki did not create a new backup")
    name = created[-1]
    with tempfile.TemporaryDirectory(prefix="vocabulary-backup-") as temporary:
        local = Path(temporary) / name
        result = fuseki.run(
            ["docker", "cp", f"{fuseki.store_container()}:/fuseki-base/backups/{name}", str(local)]
        )
        if result.returncode:
            raise RuntimeError(result.stderr.strip())
        count = quad_count(local)
        checksum = digest(local)
        destination = target / name
        if destination.exists():
            raise FileExistsError(destination)
        shutil.copyfile(local, destination)
        destination.chmod(0o600)
        manifest = {
            "file": name,
            "dataset": "vocabulary",
            "quadCount": count,
            "sha256": checksum,
            "createdAt": datetime.now(timezone.utc).isoformat().replace("+00:00", "Z"),
        }
        manifest_path = target / f"{name}.json"
        manifest_path.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
        manifest_path.chmod(0o600)
        print(json.dumps({"backup": str(destination), "manifest": str(manifest_path), **manifest}))
        return destination


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--target", default=os.environ.get("BACKUP_TARGET"))
    args = parser.parse_args()
    if not args.target:
        parser.error("--target or BACKUP_TARGET is required")
    backup(Path(args.target).resolve())


if __name__ == "__main__":
    main()
