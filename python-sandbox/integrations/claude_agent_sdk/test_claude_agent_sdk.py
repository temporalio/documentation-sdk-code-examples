import uuid
from collections.abc import AsyncIterator

import pytest
from temporalio.claude_agent_sdk import ClaudeAgentSDKPlugin
from temporalio.client import Client
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Replayer, Worker

from scripted_api import scripted_api
from workflows import AskWorkflow


@pytest.fixture
async def client() -> AsyncIterator[Client]:
    async with await WorkflowEnvironment.start_local() as env:
        yield env.client


async def test_ask_returns_the_reply(client: Client) -> None:
    task_queue = str(uuid.uuid4())

    with scripted_api({"Say hello": "Hello."}):
        async with Worker(
            client,
            task_queue=task_queue,
            workflows=[AskWorkflow],
            plugins=[ClaudeAgentSDKPlugin()],
        ):
            handle = await client.start_workflow(
                AskWorkflow.run,
                "Say hello",
                id=str(uuid.uuid4()),
                task_queue=task_queue,
            )
            result = await handle.result()

    assert result == "Hello."
    await Replayer(
        workflows=[AskWorkflow], plugins=[ClaudeAgentSDKPlugin()]
    ).replay_workflow(await handle.fetch_history())
