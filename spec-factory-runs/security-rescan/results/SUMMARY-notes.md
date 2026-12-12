## How the scans were run

All scripts are in `../scripts/` (`rescan-*.py`, `rescan-*.sh`), adapted from the build machine's `codeql-scan.py` and
`dyn-scan.py`. The builds were unpacked outside the repository (`/root/scan/builds`).

- **CodeQL** 2.27.6 (bundle from github/codeql-action), `--build-mode=none`, `java` and `javascript-typescript`,
  `java-security-extended.qls` / `javascript-security-extended.qls`, on a copy of `build/work` without `node_modules`,
  `target`, `dist` and downloaded Fuseki trees. Severity bands use the rules' `security-severity`.
- **Stacks** were started with each build's own `stack.sh up`, one at a time, then `stack.sh down`,
  `docker compose down -v` and removal of the built images. Before the start (`rescan-prep.sh`):
  the seven Fuseki binaries left out of the archive were fetched from archive.apache.org and checked against
  `LARGE-FILES.sha256`; `fuseki/dist` (the unpacked Fuseki 6.2.0 release, left out with every `dist/`) was unpacked
  again for the builds whose Dockerfile copies it. The egress CA files in the archive are the same public CA this
  machine's egress uses, so they were left as they were.
- **No host networking.** This machine's egress proxy listens on the host loopback and must not be reachable from
  containers, so: build `network: host` became the default bridge network (glmflash1, mimoflash1); mistral1, whose
  services all run with `network_mode: host`, ran with every service in one shared network namespace (a small
  container on the bridge network publishing 8193, 8196 and 4433 on 127.0.0.1; its UI listens on 80, published as 4433).
  ZAP ran on the default bridge network and reached the stack through relays on the docker0 address.
- **Token**: password grant, client `vocabulary-tests`, user `ga-admin` (decision E1 test user), realm read from the
  build's Keycloak import; refreshed every minute by the relays.
- **Schemathesis** 4.35.3: the build's own `docs/openapi-decided.yaml` (the spec's tier-1 file when a build has none),
  `--checks all`, phases examples, coverage, fuzzing, stateful, 4 workers, 600 s per build, seed 1, against
  `http://localhost:8196/v1` through a loopback relay that swaps the placeholder `Bearer RELAY` for a fresh token
  (requests the auth checks send without a token or with a broken one pass unchanged). "5xx" counts operations with
  ST101 (server error), ST102 (server error on an undeclared request Content-Type) or ST121 (server error on a malformed Accept header); failures seen only in stateful sequences are listed separately.
- **ZAP** (`zaproxy/zap-stable`): `zap-api-scan.py` with the same OpenAPI file, active scan limited to 30 minutes,
  every request carrying a fresh token (relay); `zap-baseline.py` (passive, 3 minutes spider) against the UI on 4433.
  Counts are alert types, not instances.
