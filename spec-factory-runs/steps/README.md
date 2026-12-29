# Step files for BP02B and BP02C

One small file for each step of two official Simpl-Open processes: managing vocabularies (BP02B) and managing
resource description schemas (BP02C). A person can read them, a script can check them, and a build can start from them.

Start with [OVERVIEW.md](OVERVIEW.md). It has a diagram for each process, a table of all steps, the open questions and the gaps.

These files describe the software. They do not build anything. Nothing was run: the official text, interface files and
code were only read, at the versions named in the overview.

## What is in a file

| Field | Meaning |
|---|---|
| `who` | The roles that may do it, or a note that it is automatic |
| `part`, `needs` | The part that does the work, and the parts it needs |
| `calls` | The exact call, as written in the official interface file |
| `rules` | What must be true before, what is true after, and what happens on an error |
| `proof` | Tests that show it works, each with its origin (`from`) |
| `source` | The official requirement numbers |
| `open_questions` | Where official sources disagree or say nothing, with two sides, our choice and the decision |

`from` is a requirement number, `interface` (the official interface file), `login-settings` (the official gateway
settings), `process` (the official process page), or `own` (our own addition, not asked for by an official text).

Files that end in `.00` or `.X1`, `.X2` are not steps on the official process page. They cover something that the
requirements or the interface have, but that the page gives no step.

The tests are in words. They come from the official texts and from us, not from the hidden test suite used to judge the builds.

The folder [trial](trial/README.md) holds the preparation of a build from the BP02B files.

## The check script

`python3 check.py` needs Python 3 and PyYAML. It stops with an error when:

- a field is empty, or an official step has no file;
- a call does not exist in the official interface;
- a requirement number does not exist, or belongs to another process;
- a test has no origin, or an open question does not have two sides, a proposal and a decision.

It then writes `OVERVIEW.md` again, so the diagrams and lists always match the files. `python3 check.py --check` only checks.
The arrows in the diagrams are the one part that is written in the script itself (`FLOW`).

The script compares with `official.json`, a short extract of the official files. To renew it after an official change,
use `python3 check.py --refresh DIR`, where `DIR` holds local copies in the folders `code/` and `foundations/`.

The script cannot tell whether a rule is right. A person has to read the rules.

## Decisions

All 30 proposals were accepted for this project on 28 December 2026, and the rules and tests follow them. They are not
official Simpl-Open decisions. Where they differ from the official interface, the overview lists the missing answers.

The owner added one rule for all builds on 29 December 2026: a build may remove unused parts from a third-party image when they carry
CRITICAL findings, and must write it down as a deviation.
