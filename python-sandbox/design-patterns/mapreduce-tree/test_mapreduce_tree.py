import asyncio
import uuid

import pytest
import pytest_asyncio
from temporalio.client import WorkflowExecutionStatus, WorkflowFailureError
from temporalio.exceptions import ApplicationError
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

from activities import process_leaf
from shared import MAX_DEPTH, TASK_QUEUE
from workflows import LeafWorkflow, NodeWorkflow


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def env():
    async with await WorkflowEnvironment.start_local() as env:
        async with Worker(
            env.client,
            task_queue=TASK_QUEUE,
            workflows=[NodeWorkflow, LeafWorkflow],
            activities=[process_leaf],
        ):
            yield env


@pytest.mark.asyncio(loop_scope="module")
async def test_splits_records_into_a_tree_and_aggregates_every_leaf_result(env):
    records = [f"r{i}" for i in range(20)]
    root_id = f"mapreduce-py-{uuid.uuid4()}"
    results = await env.client.execute_workflow(
        NodeWorkflow.run, args=[records, 0, ""], id=root_id, task_queue=TASK_QUEUE
    )

    # Every record's result reached the Root, once.
    assert sorted(results) == sorted(f"processed-{r}" for r in records)

    # 20 records split into two Nodes of 10, each split again into two of 5. Those
    # are at the threshold, so each starts one Leaf per record. Every child completed.
    tree = []
    for i in range(2):
        tree.append(f"{root_id}/node-d1-{i}")
        for j in range(2):
            node = f"{root_id}/node-d1-{i}/node-d2-{j}"
            tree.append(node)
            start = i * 10 + j * 5
            tree.extend(f"{node}/leaf-r{n}" for n in range(start, start + 5))
    assert len(tree) == 26
    for workflow_id in tree:
        handle = env.client.get_workflow_handle(workflow_id)
        # A child finishes after its Signal reaches the parent, so it can still be running here.
        await handle.result()
        assert (await handle.describe()).status == WorkflowExecutionStatus.COMPLETED, workflow_id

@pytest.mark.asyncio(loop_scope="module")
async def test_fails_the_workflow_when_the_tree_is_too_deep(env):
    with pytest.raises(WorkflowFailureError) as err:
        await asyncio.wait_for(
            env.client.execute_workflow(
                NodeWorkflow.run,
                args=[["r0"], MAX_DEPTH + 1, ""],
                id=f"mapreduce-py-{uuid.uuid4()}",
                task_queue=TASK_QUEUE,
            ),
            timeout=10,
        )
    assert isinstance(err.value.cause, ApplicationError)
    assert str(err.value.cause) == f"Tree depth exceeded {MAX_DEPTH}"
