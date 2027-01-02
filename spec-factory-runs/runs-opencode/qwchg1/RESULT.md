# qwchg1: the same change by a model that could run on a Mac (2 January 2027)

The owner asked for a test of a model that fits a Mac with an M5 Ultra and 96 GB of memory. Qwen3.8 Flash did the job that Mistral 5 Flash did in
[`vischg1`](../vischg1/RESULT.md): apply the owner's four changed rules ([`steps/change1`](../../steps/change1/README.md)) to the finished build
[`visteps1-fix3`](../visteps1-fix3/RESULT.md). The start, the input, the locked tests (`2f86cd46…`) and the words of the task were the same. Qwen worked
through OpenCode 1.19.6 on the OpenCode Go plan, at high effort.

**The result is the same as Mistral's, on every test.**

| | Mistral 5 Flash (`vischg1`) | Qwen3.8 Flash (`qwchg1`) |
|---|---|---|
| Suite of 345: scenarios that fail, before and after | 20, then 1 | 20, then the same 1 |
| Hidden suite of run 14, of 668 | 653 | 653, the same ones fail |
| Of these, scenarios that the new rules do not touch, of 656 | 653 | 653 |
| Factory verdict, own criteria | GOOD ENOUGH, 84 of 85 | GOOD ENOUGH, 84 of 85 |
| Server errors from random requests | 0 | 0 |
| CRITICAL / HIGH findings in the images | 0 / 40 | 0 / 42 (see below) |
| Main list / search, 95% of the requests, target 300 ms | 180 / 53 ms | 200 / 54 ms |
| New version, 95%, target 3 s; 5 MB, slowest of 3, target 30 s | 1.1 s; 7.5 s | 1.0 s; 6.8 s |
| Writing time, turns | 20 min, 145 | 24 min, 164 |
| Input tokens from cache, new input, output (millions) | 18.7, 0.17, 0.07 | 18.9, 0.19, 0.07 |
| Lines added and removed | 558, 72 | 517, 90 |
| Use of the plan | not readable | about 1% of the OpenCode month (0.37 USD at list price) |

The two extra HIGH findings are not Qwen's. They are two weaknesses in `sqlite-libs`, published on 17 December 2026, in the same store image; the
scanner's database was renewed between the two runs.

**One weakness in Qwen's code that no test finds.** On the details screen, when a status change succeeds but the reload of the versions after it
fails, Qwen's screen reports that the change failed. Mistral handled that case only
half: it reports the change correctly, but leaves the old version statuses on the screen without saying so. Qwen in turn also updated a list of
known differences that Mistral left. More in [HOW-MODELS-THINK.md](../../HOW-MODELS-THINK.md).

## What this says about the Mac

It is an upper limit, not a measurement on a Mac.

- OpenCode Go serves the full Qwen3.8 Flash. The model one can download is Qwen3.8-Flash-Next, the preview it is based on (its model card: 125 billion
  parameters with 6 billion active, plus 51 billion in a word table).
- Its files are 111 GB at 4 bits, 84 to 94 GB at 3 to 4 bits and 76 to 80 GB at 2 bits (Unsloth's GGUF files, 2 January 2027). On 96 GB the system and the
  context need room too, so a Mac with 96 GB would run about 2 to 3 bits, or keep the word table on the disk. We did not test how much quality that costs.
- A change to a finished build is a smaller task than a whole build. As the writer of a whole build, without the step files, this model scored 577 of 668.
- One run each. Equal scores here do not prove that the models are equal.

Audit: a text search over the 163 tool calls found no use of the hidden tests, other builds, this repository or the internet. All closed folders
were empty for Qwen and all it started (`helpers/oc-hidden.py`). The run's own load test crashes in its second part on the known mistake in the test, and
SonarQube did not start in time, as in the earlier runs.
