from datetime import timedelta

import pytest
import pytest_asyncio
from temporalio import activity
from temporalio.client import Client, WorkflowExecutionStatus, WorkflowHandle
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

import activities
from shared import OrderItem
from workflows import AccumulatorWorkflow

TASK_QUEUE = "event-accumulator"
batches: list[list[OrderItem]] = []


@activity.defn(name="process_items")
async def recording_process_items(bucket_key: str, items: list[OrderItem]) -> str:
    batches.append(items)
    return await activities.process_items(bucket_key, items)


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def env():
    async with await WorkflowEnvironment.start_time_skipping() as env:
        async with Worker(
            env.client,
            task_queue=TASK_QUEUE,
            workflows=[AccumulatorWorkflow],
            activities=[recording_process_items],
        ):
            yield env


@pytest.fixture(autouse=True)
def clear_batches():
    batches.clear()


async def send(client: Client, workflow_id: str, bucket_key: str, item: OrderItem) -> WorkflowHandle:
    """A producer: Signal-With-Start on the bucket's Workflow ID."""
    return await client.start_workflow(
        AccumulatorWorkflow.run,
        bucket_key,
        id=workflow_id,
        task_queue=TASK_QUEUE,
        start_signal="add-item",
        start_signal_args=[item],
    )


@pytest.mark.asyncio(loop_scope="module")
async def test_each_signal_resets_the_window_and_duplicates_are_dropped(env):
    wf_id = "accumulator-order-A"
    handle = await send(env.client, wf_id, "order-A", OrderItem("order-A", "item-1"))
    await env.sleep(timedelta(seconds=8))
    await send(env.client, wf_id, "order-A", OrderItem("order-A", "item-2"))
    await env.sleep(timedelta(seconds=8))
    await send(env.client, wf_id, "order-A", OrderItem("order-A", "item-1"))
    await send(env.client, wf_id, "order-A", OrderItem("order-B", "item-3"))
    await env.sleep(timedelta(seconds=8))
    # 24 seconds have passed, but never 10 without a Signal.
    assert (await handle.describe()).status == WorkflowExecutionStatus.RUNNING

    assert await handle.result() == "Order order-A: 2 items fulfilled"
    assert batches == [[OrderItem("order-A", "item-1"), OrderItem("order-A", "item-2")]]


@pytest.mark.asyncio(loop_scope="module")
async def test_flush_processes_the_batch_without_waiting(env):
    handle = await send(
        env.client, "accumulator-order-flush", "order-flush", OrderItem("order-flush", "item-1")
    )
    await handle.signal(AccumulatorWorkflow.flush)

    assert await handle.result() == "Order order-flush: 1 items fulfilled"


@pytest.mark.asyncio(loop_scope="module")
async def test_state_carried_from_the_previous_run_still_deduplicates(env):
    handle = await env.client.start_workflow(
        AccumulatorWorkflow.run,
        args=["order-carried", [OrderItem("order-carried", "item-1")], ["item-1"]],
        id="accumulator-order-carried",
        task_queue=TASK_QUEUE,
    )
    await handle.signal(AccumulatorWorkflow.add_item, OrderItem("order-carried", "item-1"))
    await handle.signal(AccumulatorWorkflow.add_item, OrderItem("order-carried", "item-2"))

    assert await handle.result() == "Order order-carried: 2 items fulfilled"
    assert batches == [
        [OrderItem("order-carried", "item-1"), OrderItem("order-carried", "item-2")]
    ]
