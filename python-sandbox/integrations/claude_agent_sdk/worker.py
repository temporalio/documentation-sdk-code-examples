import asyncio
import os
import tempfile

from temporalio.claude_agent_sdk import ClaudeAgentSDKPlugin
from temporalio.client import Client
from temporalio.worker import Worker

from connection_hooks import PublishStreamEvents
from connector import WorkspaceConnector
from workflows import AskWorkflow, StreamingWorkflow

TASK_QUEUE = "claude-agent-sdk"


async def main() -> None:
    client = await Client.connect(os.environ.get("TEMPORAL_ADDRESS", "localhost:7233"))

    # @@@SNIPSTART python-claude-agent-sdk-plugin
    plugin = ClaudeAgentSDKPlugin(
        connector=WorkspaceConnector(os.path.join(tempfile.gettempdir(), "agents")),
        connection_hooks=PublishStreamEvents,
    )
    # @@@SNIPEND

    # @@@SNIPSTART python-claude-agent-sdk-worker
    worker = Worker(
        client,
        task_queue=TASK_QUEUE,
        workflows=[AskWorkflow, StreamingWorkflow],
        plugins=[plugin],
    )
    # @@@SNIPEND
    await worker.run()


if __name__ == "__main__":
    asyncio.run(main())
