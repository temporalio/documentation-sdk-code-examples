import asyncio
from datetime import timedelta

import pytest
import pytest_asyncio
from temporalio.api.enums.v1 import EventType
from temporalio.client import WorkflowHandle
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

from client import start_delayed_workflow
from notification_client import schedule_notification
from shared import TASK_QUEUE
from workflows import DelayedOrderWorkflow, DelayedStartWorkflow, NotificationWorkflow


# Start delays are server behavior, so these tests run against a dev server.
# They check the delay recorded on the execution instead of waiting it out.
@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def client():
    async with await WorkflowEnvironment.start_local() as env:
        async with Worker(
            env.client,
            task_queue=TASK_QUEUE,
            workflows=[DelayedStartWorkflow, NotificationWorkflow, DelayedOrderWorkflow],
        ):
            yield env.client


async def delay(handle: WorkflowHandle) -> tuple[timedelta, bool]:
    """The start delay, and whether any Workflow Task has started yet."""
    history = await handle.fetch_history()
    started = history.events[0].workflow_execution_started_event_attributes
    task_started = any(
        e.event_type == EventType.EVENT_TYPE_WORKFLOW_TASK_STARTED for e in history.events
    )
    return started.first_workflow_task_backoff.ToTimedelta(), task_started


@pytest.mark.asyncio(loop_scope="module")
async def test_creates_the_workflow_without_running_it(client):
    handle = await start_delayed_workflow(client)
    await asyncio.sleep(1)

    assert await delay(handle) == (timedelta(seconds=30), False)
    await handle.terminate("test cleanup")


@pytest.mark.asyncio(loop_scope="module")
async def test_delays_the_notification_by_one_hour(client):
    handle = await schedule_notification(client)

    assert (await delay(handle))[0] == timedelta(hours=1)
    await handle.terminate("test cleanup")


@pytest.mark.asyncio(loop_scope="module")
async def test_regular_signal_waits_and_signal_with_start_ends_the_delay(client):
    options = dict(id="order-py-1", task_queue=TASK_QUEUE, start_delay=timedelta(hours=1))
    handle = await client.start_workflow(DelayedOrderWorkflow.run, "order-1", **options)

    # A regular Signal is buffered; the Workflow still hasn't run.
    await handle.signal(DelayedOrderWorkflow.cancel)
    await asyncio.sleep(1)
    assert (await delay(handle))[1] is False

    # Signal-With-Start ends the delay, and the Workflow sees the cancel Signals.
    await client.start_workflow(
        DelayedOrderWorkflow.run, "order-1", start_signal="cancel", **options
    )
    await handle.result()
    assert await handle.query(DelayedOrderWorkflow.get_status) == "CANCELLED"


@pytest.mark.asyncio(loop_scope="module")
async def test_processes_an_order_that_was_not_cancelled(client):
    handle = await client.start_workflow(
        DelayedOrderWorkflow.run, "order-2", id="order-py-2", task_queue=TASK_QUEUE
    )
    await handle.result()
    assert await handle.query(DelayedOrderWorkflow.get_status) == "COMPLETED"
