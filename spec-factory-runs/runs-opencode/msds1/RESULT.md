# msds1: DeepSeek writes the code through mini-SWE-agent (28 December 2026) - PAUSED, not finished

Same specification as `ocds1`; other harness for DeepSeek (mini-SWE-agent 3.1.0 instead of OpenCode) and the new checks on the
tests themselves (step 46). Code: DeepSeek V4.1 Flash (`:1214`, Ollama). Tests: Mistral 5 Flash through OpenCode.

**State:** stopped at 02:04 UTC in step `ui`: Mistral's included monthly API usage is used up. Still to do: the end of the screen
tests, the fix round, scans, random requests, load, reports. There is no factory verdict yet.

| Measure, before the fix round | Result |
|---|---|
| Hidden run-14 suite, on a copy of the build | **655 of 668**: API 581/582, store down 15/15, screens 59/71 |
| Own suite, API | 259 passed, 9 failed (7 more need the store down) |
| Own suite, screens, last run of the test writer | 48 passed, 3 failed |
| Writing the code | 1 h 37 min, 789 commands |

The details of the hidden suite stay out of this folder until the run has ended, because DeepSeek still has a fix round.

- **Interruption:** the disk filled with Docker build leftovers at 00:51 UTC. The code writer went on in the same session
  (`resume/resume-write.py`); leftovers are now removed when less than 3 GB is free.
- **Step 46** reported 4 wrong tests before the seal: 3 real (stray backslashes; Mistral corrected them, and a fourth of the
  same kind) and 1 false alarm (status of a vocabulary taken for the status of its version; Mistral left that test as it was).
- **Audit:** none of the code writer's commands touched the tests, earlier builds, this repository or Git history.
- `resume/` holds the logs and DeepSeek's sessions, with generated passwords and tokens removed.
