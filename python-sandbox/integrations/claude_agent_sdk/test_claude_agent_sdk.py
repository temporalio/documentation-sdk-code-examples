import os
import uuid
from collections.abc import AsyncIterator
from pathlib import Path

import pytest
from temporalio.claude_agent_sdk import ClaudeAgentSDKPlugin
from temporalio.client import Client
from temporalio.contrib.workflow_streams import WorkflowStreamClient
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Replayer, Worker

from connection_hooks import PublishStreamEvents
from connector import WorkspaceConnector
from scripted_api import scripted_api
from workflows import AskWorkflow, StreamingWorkflow

CHUNKS = ["One. ", "Two. ", "Three."]


@pytest.fixture
async def client() -> AsyncIterator[Client]:
    async with await WorkflowEnvironment.start_local() as env:
        yield env.client


async def test_ask_runs_in_the_workflow_workspace(
    client: Client, tmp_path: Path
) -> None:
    task_queue = str(uuid.uuid4())
    workflow_id = str(uuid.uuid4())
    with scripted_api({"Say hello": "Hello."}):
        async with Worker(
            client,
            task_queue=task_queue,
            workflows=[AskWorkflow],
            plugins=[ClaudeAgentSDKPlugin(connector=WorkspaceConnector(str(tmp_path)))],
        ):
            handle = await client.start_workflow(
                AskWorkflow.run,
                "Say hello",
                id=workflow_id,
                task_queue=task_queue,
            )
            result = await handle.result()

    assert result == "Hello."
    assert os.path.isdir(tmp_path / workflow_id)
    await Replayer(
        workflows=[AskWorkflow], plugins=[ClaudeAgentSDKPlugin()]
    ).replay_workflow(await handle.fetch_history())


async def test_streaming_publishes_each_delta(client: Client) -> None:
    task_queue = str(uuid.uuid4())

    with scripted_api({"Count": CHUNKS}):
        async with Worker(
            client,
            task_queue=task_queue,
            workflows=[StreamingWorkflow],
            plugins=[ClaudeAgentSDKPlugin(connection_hooks=PublishStreamEvents)],
        ):
            handle = await client.start_workflow(
                StreamingWorkflow.run,
                "Count to three",
                id=str(uuid.uuid4()),
                task_queue=task_queue,
            )
            stream = WorkflowStreamClient.create(client, handle.id)
            deltas = [
                item.data["event"]["delta"]["text"]
                async for item in stream.subscribe(["events"])
                if item.data["event"].get("delta", {}).get("type") == "text_delta"
            ]
            result = await handle.result()

    assert deltas == CHUNKS
    assert result == "".join(CHUNKS)
