# Business intent in Lean: a pilot on the Vocabulary Manager

This folder writes the Vocabulary Manager's core rules as a small Lean 4 model, proves properties of it, and turns
the model into a test oracle that any build can be checked against. The model follows the current decisions in
`simpl-spec-factory/components/vocabulary-manager/decisions/decisions.md` (D3, D4, D5, D7, D8, D16, D17, D46, D51, D84).

The four steps:

1. **Write the rules down** (`VocabIntent/Model.lean`): vocabularies, versions, the two statuses, the roles, and one
   `step` function. It takes a request and a store, and gives the new store and the HTTP code, checking in the D51
   order: 401, then 403, then 404, then 409, then 400, then success.
2. **Prove the invariants and look for decision conflicts** (`Access.lean`, `Lifecycle.lean`, `Scenarios.lean`).
3. **Make it an oracle** (`Oracle.lean` → `.lake/build/bin/oracle`, plus `tester/conformance.py`).
4. **Run the oracle against every build.** This needs the stacks, so it runs in a separate session. Results are in
   `results/` once that run is done.

## What is proved (checked by Lean's kernel, for every store and every request)

| Theorem | Rule | Decision |
|---|---|---|
| `unauthenticated_401` | No token gives 401, whatever the request | D17 |
| `noRole_403`, `viewer_write_403` | No role gives 403; a viewer writing gives 403 | D16, D84 |
| `viewer_read` | A viewer reads exactly what an admin reads | D16 |
| `admin_never_403` | An admin is never refused with 403 | D16 |
| `refused_changes_nothing` | Any answer of 400 or more leaves the store unchanged | D8 |
| `addVersion_single_active` | Right after a new version, it is the only ACTIVE version | D4 |
| `addVersion_keeps_vocab_status` | A new version never changes the vocabulary's status | D3 |
| `patchVocab_keeps_versions`, `setVersion_others_unchanged` | A status change touches only its target | D4 |
| `step_numbered` | After any request, every vocabulary's versions are numbered 1..n with no gaps | D7 |
| `new_number_is_max_plus_one` | A new version's number is one more than the highest | D5, D7 |

`step_numbered` is the strongest result. It is an induction over every possible sequence of requests, which is
something a test suite can only sample.

## Decision conflicts

Within the scope modelled, **the current decisions contain no contradiction**: every theorem above proved without
having to change a rule. The factory's validation steps had already resolved the conflicts in the early digests
(in earlier drafts, "at most one ACTIVE version" and "no new version on a DEPRECATED vocabulary" clashed with the
reactivation rule; the current D3 and D4 drop both).

What the model does surface is states that the decisions *allow* and a spec owner may not have meant. They are
written as executable scenarios in `Scenarios.lean`:

| # | Sequence | Outcome the decisions give | Question for the spec owner |
|---|---|---|---|
| Q1 | create, new version, reactivate v1 | Two ACTIVE versions (1 and 2) | Is "latest = highest number" (D5) enough for consumers when several are ACTIVE? |
| Q2 | create, deprecate v1 | An ACTIVE vocabulary with no ACTIVE version | Should this be refused, or the vocabulary follow its versions? |
| Q3 | create, deprecate vocabulary, new version | The new version is ACTIVE inside a DEPRECATED vocabulary | It is "effectively deprecated" at birth: is that worth allowing? |
| Q4 | create, deprecate v1, resubmit the same file | 409 identical (D46); the only way back is a PATCH | Intended? |
| Q5 | create `Colors`, create `COLORS` with invalid content | 409 duplicate before 400 invalid | Matches D51; noted for clients |
| Q6 | new version whose description differs only by spaces | 409 identical | Matches D46 (trimmed description) |

## The oracle and the tester

`lake build` (Lean 4.15.0, no dependencies) builds the library and checks all proofs. `lake build oracle` builds
the executable. It reads one request per line (tab-separated) and prints the code and vocabulary state the model
expects:

```
$ printf 'admin\tcreate\tColors\t1\tFirst\t1\nviewer\tnewVersion\tColors\t2\tx\t1\n' | .lake/build/bin/oracle
201	ACTIVE|1:A
403	ACTIVE|1:A
```

`tester/conformance.py` draws random request sequences biased towards the edge cases: identical resubmissions,
reactivations, duplicates in another letter case, invalid Turtle, and all four kinds of user. It sends each request
to a running build and to the oracle. After every request it compares the HTTP code and the vocabulary state read
back from the API (vocabulary status, version numbers and statuses). A sequence stops at the first divergence and is
reported with its trace. With 40 sequences of 25 requests, the generator reaches every code the model can return
(200, 201, 400, 401, 403, 404, 409) for every operation.

```
python3 tester/conformance.py --sequences 40 --length 25 --seed 1 --out result.json
```

## Limits of the pilot

- Modelled: create, new version, the two status changes, read, and the roles. Not modelled: validation details (the
  model only knows valid or invalid), warnings for deprecated references, search, listing, external vocabularies,
  and the UI.
- The concrete scenarios use `native_decide`, which trusts the compiled code, because the kernel cannot evaluate
  `String.toLower`. The general theorems do not depend on it.
- The oracle is only as right as the model. A divergence means the build and the model disagree; reading the decision
  says which one is wrong.
