# Running SAIL without Claude Code

Back to the [README](../README.md).

Every agent can run through [OpenCode](https://opencode.ai) instead of the Claude Code CLI (27 December 2026). Claude Code stays the default; one setting switches a project, a component or a single run.

## Set up

1. `npm install -g opencode-ai` (checked with 1.19.6).
2. In `project.yaml`, in a component's `build.yaml`, or in a file for one run (`./factory run <component> <run> --agents F.yaml`):

```yaml
agents:
  runner: opencode
  model: opencode-go/deepseek-v4.1-flash      # always provider/model; there is no default model
  models: {review_45a: mistral/mistral-large-latest}   # another model family for a review
  opencode:
    key_env: [OPENCODE_API_KEY, MISTRAL_API_KEY]       # the only keys the CLI gets
```

3. `./factory run <component> <run> --dry-run`, then without `--dry-run`.

`agents.notes_file: <path>` adds a text with facts about the machine (a proxy, where the browser is) to every new agent, on either CLI.

A login stored by `opencode auth login` works too. All settings: [`opencode_runner.py`](../pipeline/opencode_runner.py).

| Model name starts with | Provider in `guidelines/ai-risk.yaml` | Extra setting |
|---|---|---|
| `ollama/` | a model on this machine | none, uses `localhost:11434` |
| `ollama-cloud/` | Ollama Cloud | none through the local Ollama; or `provider: {ollama-cloud: {options: {baseURL: "https://ollama.com/v1", apiKey: "{env:OLLAMA_API_KEY}"}}}` |
| `opencode-go/`, `opencode/` | OpenCode's own plans | key or login |
| `deepseek/`, `mistral/` | the makers' own APIs | key or login |

Any other provider needs a line in the allow-list first. These clouds are cleared for public material only.

## Which part runs how

| Steps | Without Claude Code |
|---|---|
| 1 to 4, specification | An interactive OpenCode session with the `spec-lifecycle` skill ([installing](./skills.md)); its agents through the `task` tool or `agent_step.py` |
| 10 to 30, checks and decisions | The scripts as before; the agents with `./factory agent_step <component> 20b` (12b, 20b, 21b, 22b, 23b, 30a, 30c) |
| 40 to 70, build and verdict | `./factory run <component> <run>` |
| 80, guides | `./factory agent_step <component> 80a --run <run>` |

## What is the same, and what is not

The same: one fresh agent per brief, resumed only for its own fixes; the closed folders; the seals; a budget per agent; none of the user's own settings, skills or instruction files; tokens, turns and session in `RUN.json`.

Different:

- **The runs folder must be outside any git repository.** OpenCode does not guard folders inside the repository an agent works in, so the run refuses to start there.
- **No helpers.** An agent cannot start agents of its own, so a large step takes one longer conversation. OpenCode summarises it when the model's context is full.
- **Cost** is unknown when OpenCode has no price for the model; then `max_budget_usd` cannot stop it. Use `opencode.timeout_minutes`, or give a price in `opencode.provider`.
- **Screens.** Steps 60 and 70c look at screenshots, so they need a model that reads images.
- A shell command that names a closed folder is refused (Claude Code allows it), but a script that opens the folder itself still gets through, in both.

## Some models through mini-SWE-agent

`agents.mini_swe` sends the models you name through [mini-SWE-agent](https://mini-swe-agent.com) instead: a small agent loop whose only tool is bash. Settings: [`mini_runner.py`](../pipeline/mini_runner.py). Every command runs in a mount namespace of its own in which the closed folders are empty, so a script cannot open them either; this needs root. A failed model call is never repeated. There is no image tool, so do not give it steps 60 and 70c.

## Mistral through Vibe

`agents.vibe` sends the models you name through [Mistral Vibe](https://docs.mistral.ai/vibe/code/cli/), Mistral's own coding tool. A Mistral plan has two monthly allowances: other tools, OpenCode included, use the one for the API, Vibe uses its own. Settings: [`vibe_runner.py`](../pipeline/vibe_runner.py). It needs root: Vibe and all it starts see the closed folders as empty. The tokens are recorded, the cost is not.

## Can the suite be trusted?

`agents.suite_trust: true` adds step 46, checks on the tests themselves: [`46-suite-trust.md`](../pipeline/46-suite-trust.md). Give `models.trust_46` a model of another family than the writers of the code and of the tests.

## Not tried yet

A complete run from specification to verdict on OpenCode. Tried: a review step on DeepSeek V4.1 Flash, and the tests of `test_opencode_runner.py` with the real CLI and a scripted model. Before this runner existed, one whole code-writer step (Vocabulary Manager, DeepSeek V4.1 Flash) ran in OpenCode through a wrapper: 632 of 668 scenarios, against 643 and 623 for the same model in Claude Code.
