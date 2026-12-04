import uuid

import pytest
import pytest_asyncio
from temporalio.api.enums.v1 import EventType
from temporalio.client import Client, WorkflowExecutionStatus, WorkflowHandle
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

from async_parent import AsyncParentWorkflow
from child_workflows import (
    ApprovalWorkflow,
    ChildWorkflow,
    FulfillmentWorkflow,
    LongRunningChildWorkflow,
    Order,
)
from conditional_parent import ConditionalParentWorkflow
from fire_and_forget_parent import FireAndForgetParentWorkflow
from parallel_parent import ParallelParentWorkflow
from sync_parent import ParentWorkflow

TASK_QUEUE = "child-workflows-pattern"

WORKFLOWS = [
    ChildWorkflow,
    LongRunningChildWorkflow,
    ApprovalWorkflow,
    FulfillmentWorkflow,
    ParentWorkflow,
    AsyncParentWorkflow,
    ParallelParentWorkflow,
    FireAndForgetParentWorkflow,
    ConditionalParentWorkflow,
]


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def client():
    async with await WorkflowEnvironment.start_local() as env:
        async with Worker(env.client, task_queue=TASK_QUEUE, workflows=WORKFLOWS):
            yield env.client


async def child_workflow_ids(handle: WorkflowHandle) -> list[str]:
    """Workflow IDs of the Child Workflows a parent started, from its Event History."""
    history = await handle.fetch_history()
    return [
        e.child_workflow_execution_started_event_attributes.workflow_execution.workflow_id
        for e in history.events
        if e.event_type == EventType.EVENT_TYPE_CHILD_WORKFLOW_EXECUTION_STARTED
    ]


def new_id() -> str:
    return f"child-pattern-{uuid.uuid4()}"


@pytest.mark.asyncio(loop_scope="module")
async def test_sync_parent_waits_for_child_result(client: Client):
    result = await client.execute_workflow(
        ParentWorkflow.run, "order-1", id=new_id(), task_queue=TASK_QUEUE
    )
    assert result == "Parent received: processed order-1"


@pytest.mark.asyncio(loop_scope="module")
async def test_async_parent_returns_child_id(client: Client):
    child_id = await client.execute_workflow(
        AsyncParentWorkflow.run, "order-1", id=new_id(), task_queue=TASK_QUEUE
    )
    assert child_id.startswith("child-")
    assert await client.get_workflow_handle(child_id).result() == "processed order-1"


@pytest.mark.asyncio(loop_scope="module")
async def test_parallel_parent_joins_results_in_order(client: Client):
    handle = await client.start_workflow(
        ParallelParentWorkflow.run, ["a", "b", "c"], id=new_id(), task_queue=TASK_QUEUE
    )
    assert await handle.result() == "processed a, processed b, processed c"
    assert len(await child_workflow_ids(handle)) == 3


@pytest.mark.asyncio(loop_scope="module")
async def test_fire_and_forget_child_outlives_parent(client: Client):
    handle = await client.start_workflow(
        FireAndForgetParentWorkflow.run, "report", id=new_id(), task_queue=TASK_QUEUE
    )
    await handle.result()
    assert (await handle.describe()).status == WorkflowExecutionStatus.COMPLETED

    [child_id] = await child_workflow_ids(handle)
    child = client.get_workflow_handle(child_id)
    assert (await child.describe()).status == WorkflowExecutionStatus.RUNNING
    await child.terminate("test cleanup")


@pytest.mark.asyncio(loop_scope="module")
@pytest.mark.parametrize(
    "order, expected, children",
    [
        (Order("o-1", requires_approval=False, amount=5000), "Order o-1 fulfilled", 1),
        (Order("o-2", requires_approval=True, amount=500), "Order o-2 fulfilled", 2),
        (Order("o-3", requires_approval=True, amount=5000), "Order rejected", 1),
    ],
)
async def test_conditional_parent(client: Client, order: Order, expected: str, children: int):
    handle = await client.start_workflow(
        ConditionalParentWorkflow.run, order, id=new_id(), task_queue=TASK_QUEUE
    )
    assert await handle.result() == expected
    assert len(await child_workflow_ids(handle)) == children
