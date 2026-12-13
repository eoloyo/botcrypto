#!/usr/bin/env python3
"""fingerprint.py — hash the VISIBLE acceptance suite (playbook step 7). Record the value before a
repair round; reject the round if it changed, so the writer fixes the application, not the tests."""
import hashlib
import os

HERE = os.path.dirname(os.path.abspath(__file__))
VISIBLE = os.path.join(HERE, "visible")


def fingerprint():
    h = hashlib.sha256()
    for name in sorted(os.listdir(VISIBLE)):
        if not name.endswith(".py"):
            continue
        with open(os.path.join(VISIBLE, name), "rb") as f:
            h.update(name.encode())
            h.update(f.read())
    return h.hexdigest()


if __name__ == "__main__":
    print(fingerprint())
