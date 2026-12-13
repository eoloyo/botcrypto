# Conformance run: the Lean model against every build (13 December 2026)

Each build's stack was started on its own (API 8196, Keycloak 8193, realm `simpl` for all), then
`tester/conformance.py --sequences 40 --length 25 --seed 1` sent random request sequences to the build and to the oracle
(`.lake/build/bin/oracle`, built from the proved model) and compared the HTTP code and the vocabulary state read back
after every request. A sequence stops at its first divergence. `lake build` re-checked every proof first
(Build completed successfully, Lean 4.15.0). Raw results: `<build>.json`; a readable dump: `python3 tester/divergences.py`.

## Results

| Build | Sequences passed / 40 | Requests sent | First divergence of each kind |
|---|---|---|---|
| dsfixds1 | 39 | 989 | **A** (400 for a duplicate name in another letter case with invalid content; D51 says 409) |
| dsfixhaiku1 | 39 | 989 | **A** |
| dsfixqwen1 | 39 | 989 | **A** |
| dsflash1 | 39 | 989 | **A** |
| dsflash2 | 40 | 1000 | none |
| dsheld1 | 39 | 989 | **A** |
| dssuite1 | 39 | 989 | **A** |
| glmflash1 | 40 | 1000 | none |
| haikucc1 | 40 | 1000 | none |
| hyflash1 | 40 | 1000 | none |
| mimoflash1 | did not start | 0 | UI image runs `apk upgrade` without trusting the egress CA ("TLS: server certificate not trusted"); same outcome as in the security rescan |
| minimaxnv1 | 14 | 778 | **B** (reactivating v1 while v2 is ACTIVE answers 409 "already in status ACTIVE", yet v1 *is* made ACTIVE) in all 26 failing sequences |
| mistral1 | 0 | 274 | **C** (a new version leaves the previous version ACTIVE: `1:A,2:A`, D4 says `1:D,2:A`) in 32 sequences; **D** (creating an existing name again answers 201 and the vocabulary then lists version 1 twice; another letter case is also accepted; D37/D46 say 409) in 8 |
| mistral2 | 0 | 59 | **E** (right after a 201 create, `GET /vocabularies/{name}/versions` and `.../versions/1` answer 404 "not found"); also seen by hand: PATCH of the vocabulary answers 503, and `COLORS` is created next to `Colors` |
| mistralvibe1 | 40 | 1000 | none |
| nemotrondeep1 | did not start | 0 | its backend Dockerfile copies a prebuilt `target/*.jar` that was left out of the archive (`stack.sh` does not build it); in the security rescan, with the jar present, it failed later on `apk add` without the egress CA |
| qwenflash1 | 40 | 1000 | none |
| qwengate1 | 40 | 1000 | none |
| sonnetcc1 | 40 | 1000 | none |

8 builds conform on every sampled sequence, 6 fail one sequence for the same reason, 3 fail widely, 2 do not start.

## Divergences grouped by cause

**A. Content validated before the case-insensitive duplicate check** (dsflash1, dsheld1, dssuite1 and the three
repairs dsfixds1, dsfixhaiku1, dsfixqwen1). Sequence 5, step 14: `Li…N1` exists, an admin creates `LI…N1` (same
name, other letter case) with invalid Turtle. The model answers 409 (duplicate, D37) because D51 puts 409 before
content validation; the builds answer 400 "invalid Turtle syntax". With the exact same letter case they answer 409
correctly (checked by hand on dsfixhaiku1), so the exact-name check runs early and the case-insensitive one only after
the content is parsed. The builds' own `docs/api.md` states the D51 order ("404, 409 (duplicate name, …), then content
validation"), so this is a build bug, not a model reading. All six share DeepSeek V4.1 Flash's first build; DeepSeek's
second build with the same settings (dsflash2) does not have it, and none of the three repairs touched it.

**B. Version reactivation reported as a conflict although it was applied** (minimaxnv1). Reactivating an older
version while another version is ACTIVE (allowed by D4: several ACTIVE versions) answers 409, and the state read back
shows the change was made, so the client is told the request was refused when it was not (D8: a refusal changes
nothing). Cause in the source: all versions of a vocabulary sit in one graph, and `executeConditionalUpdate` decides
"did the status change?" by reading the status of the *first* resource in that graph (`LIMIT 1`), which is often
another version. Every one of the 26 failing sequences stops here; it hides whatever comes after.

**C. A new version does not deprecate the previous ACTIVE version** (mistral1). D4: creating a version sets every
older ACTIVE version to DEPRECATED. mistral1 keeps them ACTIVE, so after two uploads both versions are ACTIVE.

**D. No duplicate-name check** (mistral1). Its `vocabularyExists` query binds the subject to the fixed IRI
`…#vocabulary` (`setIri("v", …)`) while vocabularies are stored under `…vocabulary/<Name>`, so the check never matches.
A second create of the same name gives 201 and stacks another "version 1" (seen up to eight copies); another letter
case gives a second vocabulary.

**E. Versions unreadable** (mistral2). Every version endpoint answers 404 "Vocabulary … was not found" for a
vocabulary that `GET /vocabularies/{name}` and the list return. The model cannot compare any state after the first
create, so all 40 sequences stop at their first successful create. Probed by hand on the running stack: names without
digits (`Colors`) behave the same; a new version returns 201; PATCH of the vocabulary answers 503; `COLORS` is accepted next to `Colors` (no case-insensitive duplicate check either). The build is unfinished
(no BUILD-LOG), which matches the "Mistral Large 4 (high), unfinished" row of COMPARISON.md.

No divergence pointed to a model error. Each one was checked against the build's own docs or the decision the model
cites. The decisions file in Barry Nauta's `simpl-spec-factory` was not reachable from this session (not on GitHub or
code.europa.eu under that name), so D51 was checked against the decided order the builds copied into `docs/api.md`.

## What the model caught that the acceptance suites apparently did not

The three repairs score 667 of 668 on the run-14 suite (the one failure left is a percent-encoding rule) and 283 of 293
on the dssuite1 suite, and dsheld1 scores 293 of 293 on dssuite1, yet all four answer 400 instead of 409 when a name is
reused in another letter case with invalid content. Neither suite combines those two conditions in one request. The
random sequences reach that combination in about one sequence in forty, and the model knows the D51 order for every
combination of failures. The other wide failures (minimaxnv1's 409-but-applied reactivation, mistral1's missing D4
deprecation and duplicate check) are in builds the suites already scored low (485, 214 and 340 of 668). The totals
alone do not show whether the suites caught these particular rules. For minimaxnv1, though, the bug needs a state
the suites rarely build: two versions, an older one reactivated while a newer one is still ACTIVE. That is the "several ACTIVE
versions" case that D4 allows and the model surfaced as question Q1.

## How the run was set up (differences from the security rescan)

- Runner: `tester/run-build.sh <run>` (reuses `security-rescan/scripts/rescan-prep.sh` and the teardown of
  `rescan-stack.sh`: `stack.sh down`, `docker compose down -v`, images removed). It waits until `/health`, the token
  endpoint and an authenticated `GET /vocabularies` all answer 200. Builds were unpacked in `/root/scan/builds` and
  the seven Fuseki binaries fetched again and checked against `LARGE-FILES.sha256`.
- The single egress CA that `rescan-prep.sh` places (`/root/scan/egress-ca-prod.pem`) is this machine's egress gateway
  root CA; with the first CA tried, dsflash2's `apk upgrade` failed and it was rerun.
- Docker Hub rate-limited pulls (429) halfway through; dockerd then used `mirror.gcr.io` as registry mirror, and the
  builds that had failed on it (mistralvibe1, qwenflash1) were rerun.
- mistral1: its Fuseki image runs as uid 1000 on a new root-owned volume, so TDB2 could not open its database
  ("Permission denied") and every request got 503. For this run Fuseki ran as root (`user: "0"` in the compose override
  that `rescan-prep.sh` writes); nothing else changed.

## Tester changes

- `conformance.py`: when `GET /vocabularies/{name}/versions` does not answer 200, the state is read from
  `GET …/versions/1, 2, …` until 404, and the failure is counted under `version_list_failed`. Listing is outside the
  model, so a broken list should not hide the rules. It changed no verdict: in mistral2, the only build with a failing
  list, the single-version reads fail too.
- No other change was needed. On the first two builds (dsfixds1, dsfixhaiku1) the only divergence was checked by hand
  and is real (A). Field names (`status`, `version`, `items`, `totalPages`), the `pageSize` maximum (100) and the name
  pattern match the decided OpenAPI.
- Limits of the sampling: a sequence stops at its first divergence, so a build with a frequent bug (B, C, E) is only
  tested up to that bug. A repeat with the bug's operation left out of the generator would show what lies behind it.
