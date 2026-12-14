# Lessons for the software factory

Two questions came out of the builds:
- Why did the Claude Sonnet and Haiku builds not have the defects the others had?
- What can the factory take from the software processes of the automotive, space and medical industries?

The answers point the same way: the factory should not trust what a code writer says about its own work, and should
prove each critical rule independently.

## 1. Why the Sonnet and Haiku builds did not have these defects

### What the builds show

On a first build by one model, with no repair, Claude Sonnet 5.5 and Claude Haiku 5.5 are at the top on all three
independent checks:

| Check | Sonnet (sonnetcc1) | Haiku (haikucc1) | Best other first build |
|---|---|---|---|
| Claude's run-14 suite (668) | 664 | 651 | DeepSeek V4.1 Flash, 643 |
| DeepSeek's dssuite1 (293) | 278 | 281 | DeepSeek V4.1 Flash, 278 |
| Lean oracle conformance (40 sequences) | 40/40 | 40/40 | several at 40/40 |
| Security scans | among the cleanest | among the cleanest | |

The difference is in how they worked, more than in the code itself. Sonnet's `BUILD-LOG.md` lists what it ran before
it stopped:
- `stack.sh up`, with the stack healthy;
- `smoke.sh`, which passed (401, 403, 405, external vocabularies, UI);
- `mvn verify`: 106 backend tests, 93.5% line and 81.9% branch coverage;
- `npm test`: 60 UI tests;
- the store-down scripts;
- eleven points where the spec left it guessing, each with what it chose.

One line explains why the bug the Lean run found is not in this build: "**Check order is fixed by a test: 405, 401,
40…**". Sonnet read D51 (the check order) and wrote a test that pins it. The six DeepSeek-derived builds ran the content
validation before the case-insensitive duplicate check, and nothing in their own tests caught it.

The other builds:
- **gpt-oss 120b** wrote "stack starts, smoke test passed" without running either. Its stack does not start.
- **minimaxnv1** has a 184-line build log with no run of the stack, the smoke test or the suites. Its "409, but the
  change was applied" bug shows the first time anyone reactivates a version and reads the state back.
- **mistral1**'s duplicate check queries a fixed address that never matches. One test that creates the same name twice
  would have caught it.

The decisive habit is proving a claim before making it. Writing better code line by line matters less.

### Likely reasons (not all proven)

1. **Trained for long agentic work in this harness.** Every model ran inside Claude Code. Claude models are trained on
   its tool format and its loop: read, edit, run, check. The others reach it through a translation proxy, and some lost
   tool calls or stalled.
2. **Holding 224 decisions in mind.** A model that loses decisions as its context fills up starts guessing. gpt-oss,
   with a 131k-token context, gave up almost at once.
3. **Knowing when the work is done.** The weak builds either stopped early and declared success (gpt-oss in 2 minutes,
   mistral1 in 3) or did not converge (minimaxnv1: 700 turns, 8 hours).

### Caveats

- **Home advantage.** Barry's factory, its prompts, the reference build (run 14) and the main judge suite were made with
  Claude. The result holds on the two checks Claude did not write: DeepSeek's suite and the Lean oracle. Part of the gap
  may still be home advantage.
- **One build each.** Two DeepSeek V4.1 Flash builds with the same settings differed by 20 points. One Sonnet run and one
  Haiku run do not show how steady they are.
- **Not flawless.** Haiku scored 651 of 668 and Sonnet 664. The security scans were cleanest for these two, but not
  empty. The one Haiku build on another harness (OpenCode) was stopped for budget before it compiled, so we have no
  comparison of the same model in two harnesses.
- **Price.** DeepSeek V4.1 Flash got 643 for about 3% of an Ollama week. Repaired from its failure list, by any of three
  models, it reached 667, above Sonnet.

### What it means for the factory

What Sonnet did by habit, the factory can require of every model:
- a test per critical decision, checked by mutation testing;
- a judge that ignores the model's own report;
- a gate that makes the model run the stack and the suites before it may stop.

With that in place, a cheap model plus repair already matches Sonnet here.

## 2. What to take from automotive, space and medical software

These industries assume both the developer and the developer's account of the work can be wrong. Their process makes
someone other than the author prove the work is right. That is the situation of an AI code writer.

| Practice | Where it comes from | In this factory |
|---|---|---|
| **Tool qualification** | Aviation DO-330, automotive ISO 26262 part 8 | A tool that can put an error into the product must be qualified, or everything it produces must be checked independently. An AI model cannot be qualified, so the second applies. Step 70 (verify) ignores the model's FINAL-REPORT; a build counts only on what the judge observes. |
| **Independent verification and validation (IV&V)** | ESA's ECSS standards, NASA IV&V, DO-178C at the higher levels | The test writer and the code writer are different models. At least two independently written suites are required. Here the two suites disagreed in useful ways, and the Lean oracle caught a bug both missed. |
| **Integrity levels** | Automotive ASIL A–D, aviation DAL A–E, medical IEC 62304 classes A–C | Each decision gets a criticality tag. Access control (D16, D17), "a refusal changes nothing" (D8) and versioning (D4, D7) are critical: formal model, oracle testing, the strictest coverage. Listing and search get ordinary suite tests. |
| **Back-to-back testing** | Automotive model-based development | A reference model and the generated code get the same inputs, and their outputs must match. The Lean pilot did this on 17 builds and found five classes of real bugs. Make oracle conformance a gate at step 70 for every critical capability. |
| **Two-way traceability** | DO-178C, Automotive SPICE (ASPICE), medical design controls | Every decision traces to code and to a test that fails when the decision is violated. Every piece of code traces back to a decision. Code that cites no decision is flagged as an unrecorded new requirement or dead code. Such new requirements go back to the spec owners, as the Lean questions Q1–Q4 did. TRACEABILITY.md is checked by a machine. |
| **Structural coverage (MC/DC)** | DO-178C, ISO 26262 coverage tables | For critical code, every condition must be shown to change the decision on its own. The 400-instead-of-409 bug lives in such a condition (duplicate name *and* invalid content). Measure it on the request-handling code of critical decisions, or use mutation testing (PIT for Java) as a cheaper stand-in. |
| **Hazard analysis before design** | FMEA, fault trees, STPA, medical ISO 14971 | Between steps 10 and 30, list what can go wrong, then give each hazard a control and a test. The store-down suite is one hazard turned into tests. The others here were found by accident: a refusal that changes state, duplicate vocabularies, a build killed by a container restart. |
| **Management of third-party code ("SOUP")** | IEC 62304 | Allowlisted versions only, images pinned by digest, an SBOM checked at build time, and a block on any unlisted dependency. Seen here: gpt-oss invented a Fuseki image, nemotron invented image digests, qwenflash1 shipped an nginx with 26 known vulnerabilities. |
| **Configuration baselines and reproducibility** | All three industries | A released build is frozen with its suite fingerprint, model, prompt, seed and decisions version. Pass rates are reported over several builds, not one lucky run. Two identical DeepSeek builds here differed by 20 points. |
| **N-version programming** | Airbus flight controls | Several models already give independent implementations. Running two of them side by side on the same inputs is an oracle that needs no formal model. |
| **Safety case** | Rail, aviation, medical (often written in GSN notation) | The release decision becomes a structured argument: claim, evidence (tests, proofs, scans), and the residual risk a named person accepts. This answers how a human approves AI-written work. |
| **Formal problem reports** | IEC 62304, ASPICE | Every divergence is classified as a fault in the code, the spec or the test. In the Lean run each was traced this way, which led to fixing the tester, not the model. |
| **Coding standards checked by tools** | MISRA (automotive) | A short rule set per stack, enforced at build time: no disabled CSRF protection, no unbounded regular expressions, no containers running as root. Most CodeQL and SpotBugs findings here would become build failures instead of reports. |

### What not to copy

- the volume of paperwork;
- manual review gates on every artefact;
- multi-year tool qualification.

Those suit hand-written code built slowly. Where the code is disposable, the checks must be strict and automatic, and
people review the spec, the hazards and the release decision.

### Where to start

1. The judge ignores the model's own report and counts only independent evidence.
2. Dependencies and images come from an allowlist, pinned.
3. Decisions are tagged by criticality.
4. Critical decisions get oracle conformance plus mutation testing.
5. A hazard table is added at the spec steps.
6. Pass rates are reported over several builds.

Items 1, 2 and 4 can be tried on the Vocabulary Manager with what this repository already has: the judge suites,
`security-rescan/`, and `lean-intent/` (the model, the oracle and the conformance tester).
