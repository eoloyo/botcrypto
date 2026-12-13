#!/usr/bin/env python3
"""Stateful random-sequence conformance tester for a Vocabulary Manager build.

The Lean model (../VocabIntent) is the oracle: ../.lake/build/bin/oracle reads one request per line and prints the
status code and vocabulary state the model expects. This script draws random request sequences, sends each request
to the build's API and to the oracle, and after every request compares
  - the HTTP status code, and
  - the vocabulary state read back from the API (vocabulary status, version numbers and version statuses)
with the oracle's answer. A sequence stops at its first divergence, which is reported with the trace that led to it.

Usage: conformance.py [--sequences 40] [--length 25] [--seed 1] [--api http://localhost:8196/v1]
                      [--token-url http://localhost:8193/realms/simpl/protocol/openid-connect/token]
                      [--out result.json]
Test users and password are those of decision E1 (the judge suite's vmtest/config.py).
"""
import argparse
import json
import os
import random
import subprocess
import sys
import time

import requests

HERE = os.path.dirname(os.path.abspath(__file__))
ORACLE = os.path.join(os.path.dirname(HERE), ".lake", "build", "bin", "oracle")
USERS = {"admin": "ga-admin", "viewer": "ga-viewer", "norole": "ga-norole"}
PASSWORD = "Password1!"  # E1 test credential, the same in every generated stack
SKOS = "http://www.w3.org/2004/02/skos/core#"


class Oracle:
    def __init__(self):
        self.p = subprocess.Popen([ORACLE], stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True, bufsize=1)

    def ask(self, line):
        self.p.stdin.write(line + "\n")
        self.p.stdin.flush()
        code, state = self.p.stdout.readline().rstrip("\n").split("\t", 1)
        return code, state

    def close(self):
        self.p.stdin.close()
        self.p.wait()


class Api:
    def __init__(self, base, token_url):
        self.base, self.token_url, self.tokens = base.rstrip("/"), token_url, {}
        self.list_fallbacks = {}  # status code of a failed GET .../versions -> times read one by one instead

    def token(self, user):
        if user == "anonymous":
            return None
        tok = self.tokens.get(user)
        if tok and tok[1] - time.time() > 20:
            return tok[0]
        r = requests.post(self.token_url, timeout=30, data={
            "grant_type": "password", "client_id": "vocabulary-tests", "username": USERS[user],
            "password": PASSWORD, "scope": "openid"})
        r.raise_for_status()
        b = r.json()
        self.tokens[user] = (b["access_token"], time.time() + float(b.get("expires_in", 60)))
        return b["access_token"]

    def send(self, user, method, path, **kw):
        h = {"Accept": "application/json"}
        t = self.token(user)
        if t:
            h["Authorization"] = f"Bearer {t}"
        return requests.request(method, self.base + path, headers=h, timeout=60, **kw)

    def state(self, name):
        """The vocabulary as the API shows it to an admin, in the oracle's notation."""
        r = self.send("admin", "GET", f"/vocabularies/{name}")
        if r.status_code == 404:
            return "-"
        if r.status_code != 200:
            return f"?GET {r.status_code}"
        status = r.json().get("status")
        items, page = [], 1
        while True:
            r = self.send("admin", "GET", f"/vocabularies/{name}/versions", params={"page": page, "pageSize": 100})
            if r.status_code != 200:
                # Listing is outside the model: when the version list itself fails, read the versions one by one
                # (GET .../versions/1, 2, ... until 404) so the rules can still be compared; counted in the result.
                items = self.versions_one_by_one(name)
                if items is None:
                    return f"?GET versions {r.status_code}"
                self.list_fallbacks[r.status_code] = self.list_fallbacks.get(r.status_code, 0) + 1
                break
            b = r.json()
            items += b.get("items", [])
            if page >= int(b.get("totalPages") or 1):
                break
            page += 1
        vs = sorted((int(i["version"]), "A" if i.get("status") == "ACTIVE" else "D") for i in items)
        return f"{status}|" + ",".join(f"{n}:{s}" for n, s in vs)

    def versions_one_by_one(self, name):
        items = []
        for k in range(1, 200):
            r = self.send("admin", "GET", f"/vocabularies/{name}/versions/{k}")
            if r.status_code == 404:
                return items
            if r.status_code != 200:
                return None
            items.append(r.json())
        return items


def turtle(run, name, cid, valid):
    if not valid:
        return f"@prefix ex: <https://example.org/{run}/{name}#> .\nex:Scheme a ex:Broken ;; this is not Turtle {cid}\n".encode()
    ns = f"https://example.org/{run}/{name.lower()}#"
    return (f"@prefix skos: <{SKOS}> .\n@prefix ex: <{ns}> .\n\nex:Scheme a skos:ConceptScheme ;\n"
            f"    skos:prefLabel \"{name}\"@en ;\n    skos:definition \"Revision {cid}\" .\n").encode()


def perform(api, run, req):
    user, op, args = req[0], req[1], req[2:]
    if op == "create":
        name, cid, desc, valid = args
        parts = {"name": (None, name), "description": (None, desc), "changelog": (None, "Initial version."),
                 "vocabularyFile": ("vocabulary.ttl", turtle(run, name, cid, valid == "1"), "text/turtle")}
        return api.send(user, "POST", "/vocabularies", files=parts)
    if op == "newVersion":
        name, cid, desc, valid = args
        parts = {"description": (None, desc), "changelog": (None, f"Change {cid}"),
                 "vocabularyFile": ("vocabulary.ttl", turtle(run, name, cid, valid == "1"), "text/turtle")}
        return api.send(user, "POST", f"/vocabularies/{name}/versions", files=parts)
    if op == "patchVocab":
        return api.send(user, "PATCH", f"/vocabularies/{args[0]}", json={"status": args[1]})
    if op == "patchVersion":
        return api.send(user, "PATCH", f"/vocabularies/{args[0]}/versions/{args[1]}", json={"status": args[2]})
    if op == "read":
        return api.send(user, "GET", f"/vocabularies/{args[0]}")
    raise ValueError(op)


class Generator:
    """Random requests, biased towards the interesting paths: identical resubmissions, reactivations,
    case-insensitive duplicates, invalid content, and every role."""

    def __init__(self, rng, run, seq):
        self.rng, self.run = rng, run
        self.names = [f"Li{run}S{seq}N{i}" for i in range(2)]
        self.history = {}  # lowercase name -> list of (cid, desc) of versions the oracle accepted
        self.cid = 0

    def next(self):
        r = self.rng
        user = r.choices(["admin", "viewer", "norole", "anonymous"], [80, 10, 5, 5])[0]
        name = r.choice(self.names)
        known = self.history.get(name.lower())
        if not known or r.random() < 0.08:
            # a duplicate in another letter case (still PascalCase) only once the name exists
            spelled = name.upper() if known and r.random() < 0.5 else name
            self.cid += 1
            desc = f"Desc {self.cid}"
            return [user, "create", spelled, str(self.cid), desc, "0" if r.random() < 0.1 else "1"]
        kind = r.choices(["new", "same", "patchVocab", "patchVersion", "read"], [30, 10, 15, 30, 10])[0]
        if kind == "same":  # identical to the latest version, sometimes with extra spaces in the description
            cid, desc = known[-1]
            if r.random() < 0.3:
                desc = f"  {desc} "
            return [user, "newVersion", name, cid, desc, "1"]
        if kind == "new":
            self.cid += 1
            return [user, "newVersion", name, str(self.cid), f"Desc {self.cid}", "0" if r.random() < 0.1 else "1"]
        status = r.choice(["ACTIVE", "DEPRECATED"])
        if kind == "patchVocab":
            return [user, "patchVocab", name, status]
        if kind == "patchVersion":
            n = r.randint(1, len(known) + (1 if r.random() < 0.1 else 0))
            return [user, "patchVersion", name, str(n), status]
        return [user, "read", name]

    def canonical(self, name):
        return next(n for n in self.names if n.lower() == name.lower())

    def accepted(self, req, code):
        if code == "201" and req[1] in ("create", "newVersion"):
            self.history.setdefault(req[2].lower(), []).append((req[3], req[4].strip()))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--sequences", type=int, default=40)
    ap.add_argument("--length", type=int, default=25)
    ap.add_argument("--seed", type=int, default=1)
    ap.add_argument("--api", default="http://localhost:8196/v1")
    ap.add_argument("--token-url", default="http://localhost:8193/realms/simpl/protocol/openid-connect/token")
    ap.add_argument("--out")
    a = ap.parse_args()
    run = f"{a.seed}x{int(time.time()) % 100000}"
    api = Api(a.api, a.token_url)
    results = {"seed": a.seed, "run": run, "sequences": a.sequences, "length": a.length,
               "requests": 0, "passed_sequences": 0, "divergences": []}
    for s in range(a.sequences):
        rng = random.Random(a.seed * 100003 + s)
        gen, oracle, trace = Generator(rng, run, s), Oracle(), []
        ok = True
        for _ in range(a.length):
            req = gen.next()
            line = "\t".join(req)
            want_code, want_state = oracle.ask(line)
            try:
                resp = perform(api, run, req)
                got_code = str(resp.status_code)
                got_state = api.state(gen.canonical(req[2]))
            except requests.RequestException as e:
                got_code, got_state, resp = "EXC", str(e)[:200], None
            results["requests"] += 1
            trace.append({"request": line, "expected": [want_code, want_state], "got": [got_code, got_state]})
            gen.accepted(req, want_code)
            if got_code != want_code or got_state != want_state:
                body = resp.text[:400] if resp is not None else ""
                results["divergences"].append({"sequence": s, "kind": "code" if got_code != want_code else "state",
                                               "trace": trace, "body": body})
                ok = False
                break
        oracle.close()
        results["passed_sequences"] += ok
        print(f"sequence {s}: {'ok' if ok else 'DIVERGED at step ' + str(len(trace))}", flush=True)
    if api.list_fallbacks:
        results["version_list_failed"] = {str(k): n for k, n in api.list_fallbacks.items()}
    print(json.dumps({k: v for k, v in results.items() if k != "divergences"}))
    if a.out:
        with open(a.out, "w") as f:
            json.dump(results, f, indent=1)


if __name__ == "__main__":
    sys.exit(main())
