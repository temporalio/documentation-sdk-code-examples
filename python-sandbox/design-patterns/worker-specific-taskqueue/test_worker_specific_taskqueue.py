import asyncio
import contextlib
import os
import tempfile
import uuid

import pytest
import pytest_asyncio
from temporalio.api.enums.v1 import EventType
from temporalio.client import Client, WorkflowHandle
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

from activities import StoreActivities
from shared import DEFAULT_TASK_QUEUE
from worker import create_workers
from workflows import FileProcessingWorkflow


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def env():
    async with await WorkflowEnvironment.start_local() as env:
        yield env


async def new_host(env: WorkflowEnvironment, name: str) -> tuple[StoreActivities, Worker, Worker]:
    # Each host has its own connection, as if it ran in its own process.
    client = await Client.connect(env.client.service_client.config.target_host)
    activities = StoreActivities(f"FileProcessing-{name}-{uuid.uuid4()}")
    return (activities, *create_workers(client, activities))


def input_file(text: str) -> tuple[str, str]:
    directory = tempfile.mkdtemp()
    source = os.path.join(directory, "input.txt")
    with open(source, "w") as f:
        f.write(text)
    return source, os.path.join(directory, "output.txt")


async def scheduled_task_queues(handle: WorkflowHandle) -> list[tuple[str, str]]:
    """The Activity type and Task Queue of every Activity the Workflow scheduled."""
    events = (await handle.fetch_history()).events
    return [
        (
            e.activity_task_scheduled_event_attributes.activity_type.name,
            e.activity_task_scheduled_event_attributes.task_queue.name,
        )
        for e in events
        if e.event_type == EventType.EVENT_TYPE_ACTIVITY_TASK_SCHEDULED
    ]


@pytest.mark.asyncio(loop_scope="module")
async def test_processes_and_uploads_on_the_host_that_downloaded(env):
    hosts = [await new_host(env, name) for name in ("host1", "host2")]
    host_queues = {activities.host_task_queue for activities, _, _ in hosts}
    async with contextlib.AsyncExitStack() as stack:
        for _, default_worker, host_worker in hosts:
            await stack.enter_async_context(default_worker)
            await stack.enter_async_context(host_worker)

        files = [input_file(f"file {i}") for i in range(4)]
        handles = [
            await env.client.start_workflow(
                FileProcessingWorkflow.run,
                args=[source, destination],
                id=f"file-processing-py-{uuid.uuid4()}",
                task_queue=DEFAULT_TASK_QUEUE,
            )
            for source, destination in files
        ]
        await asyncio.gather(*(h.result() for h in handles))

    for i, (_, destination) in enumerate(files):
        with open(destination) as f:
            assert f.read() == f"FILE {i}"
    for handle in handles:
        # Download ran on the shared queue; process and upload ran on one host's queue.
        scheduled = await scheduled_task_queues(handle)
        assert [name for name, _ in scheduled] == ["download", "process", "upload"]
        assert scheduled[0][1] == DEFAULT_TASK_QUEUE
        assert scheduled[1][1] == scheduled[2][1] and scheduled[1][1] in host_queues


@pytest.mark.asyncio(loop_scope="module")
async def test_retries_the_sequence_on_another_host_when_the_host_is_gone(env):
    lost, lost_default_worker, _ = await new_host(env, "lost")
    healthy, healthy_default_worker, healthy_host_worker = await new_host(env, "healthy")
    source, destination = input_file("survives a lost host")

    # Only the lost host polls the shared queue, so it downloads the file.
    async with lost_default_worker:
        handle = await env.client.start_workflow(
            FileProcessingWorkflow.run,
            args=[source, destination],
            id=f"file-processing-py-{uuid.uuid4()}",
            task_queue=DEFAULT_TASK_QUEUE,
        )
        while ("process", lost.host_task_queue) not in await scheduled_task_queues(handle):
            await asyncio.sleep(0.1)
    # The lost host's host-specific Worker never runs, so process times out after
    # the 10-second Schedule-to-Start timeout and the Workflow starts over.
    async with healthy_default_worker, healthy_host_worker:
        await handle.result()

    with open(destination) as f:
        assert f.read() == "SURVIVES A LOST HOST"
    assert await scheduled_task_queues(handle) == [
        ("download", DEFAULT_TASK_QUEUE),
        ("process", lost.host_task_queue),
        ("download", DEFAULT_TASK_QUEUE),
        ("process", healthy.host_task_queue),
        ("upload", healthy.host_task_queue),
    ]
