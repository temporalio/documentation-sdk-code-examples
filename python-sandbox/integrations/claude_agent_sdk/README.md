# Claude Agent SDK integration (Python)

Snippets for the [Claude Agent SDK integration](https://docs.temporal.io/develop/python/integrations/claude-agent-sdk)
page. The [samples-python Claude Agent SDK samples](https://github.com/temporalio/samples-python/tree/main/claude_agent_sdk_plugin)
cover each feature end to end.

| File | Purpose |
|---|---|
| `workflows.py` | `AskWorkflow` asks Claude Code through `TemporalClaudeSDKClient`. `StreamingWorkflow` names a Workflow Stream topic in its query context. |
| `connection_hooks.py` | `PublishStreamEvents` publishes stream events to that topic from the Worker. |
| `connector.py` | `WorkspaceConnector` runs Claude Code in a working directory of its own for each Workflow. |
| `default_worker.py` | Registers `AskWorkflow` with a default `ClaudeAgentSDKPlugin()`. |
| `worker.py` | Registers both Workflows with a `ClaudeAgentSDKPlugin` that uses the custom connector and connection hooks. |
| `scripted_api.py` | A scripted Anthropic API, so the tests run without an API key. |

## Run the tests

```bash
uv run pytest
```

`temporalio-claude-agent-sdk` comes from a branch of
[temporalio/ai-integrations#759](https://github.com/temporalio/ai-integrations/pull/759) until that change is released.
