# Claude Agent SDK integration (Python)

Snippets for the [Claude Agent SDK integration](https://docs.temporal.io/develop/python/integrations/claude-agent-sdk)
page. The [samples-python Claude Agent SDK samples](https://github.com/temporalio/samples-python/tree/main/claude_agent_sdk_plugin)
cover each feature end to end.

| File | Purpose |
|---|---|
| `workflows.py` | `AskWorkflow` asks Claude Code through `TemporalClaudeSDKClient`. |
| `worker.py` | Registers `AskWorkflow` with `ClaudeAgentSDKPlugin()`. |
| `scripted_api.py` | A scripted Anthropic API, so the tests run without an API key. |

## Run the tests

```bash
uv run pytest
```

`temporalio-claude-agent-sdk` comes from a branch of
[temporalio/ai-integrations#759](https://github.com/temporalio/ai-integrations/pull/759) until that change is released.
