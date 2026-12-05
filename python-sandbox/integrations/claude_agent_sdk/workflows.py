from datetime import timedelta

from claude_agent_sdk import ClaudeAgentOptions, ResultMessage
from temporalio import workflow
from temporalio.claude_agent_sdk import TemporalClaudeSDKClient
from temporalio.contrib.workflow_streams import WorkflowStream
from temporalio.exceptions import ApplicationError


@workflow.defn
class AskWorkflow:
    @workflow.run
    async def run(self, prompt: str) -> str:
        options = ClaudeAgentOptions(setting_sources=[])

        # @@@SNIPSTART python-claude-agent-sdk-client
        client = TemporalClaudeSDKClient(options)
        async with client:
            await client.query(prompt)
            # @@@SNIPEND

            async for message in client.receive_response():
                if isinstance(message, ResultMessage):
                    if message.is_error:
                        raise ApplicationError(message.result or "")

                    return message.result or ""

        raise ApplicationError("Claude Code ended the turn without a result")


@workflow.defn
class StreamingWorkflow:
    @workflow.init
    def __init__(self, prompt: str) -> None:
        self.stream = WorkflowStream()

    @workflow.run
    async def run(self, prompt: str) -> str:
        options = ClaudeAgentOptions(include_partial_messages=True, setting_sources=[])
        client = TemporalClaudeSDKClient(options)
        async with client:
            # @@@SNIPSTART python-claude-agent-sdk-streaming-query
            await client.query(prompt, query_context="events")
            # @@@SNIPEND

            async for message in client.receive_response():
                if isinstance(message, ResultMessage):
                    if message.is_error:
                        raise ApplicationError(message.result or "")

                    await workflow.sleep(timedelta(milliseconds=500))
                    return message.result or ""

        raise ApplicationError("Claude Code ended the turn without a result")
