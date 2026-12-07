import asyncio

from temporalio.claude_agent_sdk import ClaudeAgentSDKPlugin
from temporalio.client import Client
from temporalio.worker import Worker

from workflows import AskWorkflow


async def main() -> None:
    client = await Client.connect("localhost:7233")

    # @@@SNIPSTART python-claude-agent-sdk-worker
    worker = Worker(
        client,
        task_queue="claude-agent-sdk",
        workflows=[AskWorkflow],
        plugins=[ClaudeAgentSDKPlugin()],
    )
    # @@@SNIPEND
    await worker.run()


if __name__ == "__main__":
    asyncio.run(main())
