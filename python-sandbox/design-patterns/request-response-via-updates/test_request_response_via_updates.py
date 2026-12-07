import pytest
import pytest_asyncio
from temporalio.client import WorkflowUpdateFailedError
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

from workflows import MAX_TASKS, TaskWorkflow

TASK_QUEUE = "request-response-via-updates"


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def client():
    async with await WorkflowEnvironment.start_local() as env:
        async with Worker(env.client, task_queue=TASK_QUEUE, workflows=[TaskWorkflow]):
            yield env.client


@pytest.mark.asyncio(loop_scope="module")
async def test_assign_task_returns_a_typed_result(client):
    handle = await client.start_workflow(
        TaskWorkflow.run, id="tasks-py-1", task_queue=TASK_QUEUE
    )

    first = await handle.execute_update(TaskWorkflow.assign_task, "review")
    second = await handle.execute_update(TaskWorkflow.assign_task, "deploy")

    assert first.task_name == "review"
    assert first.total_tasks == 1
    assert second.total_tasks == 2
    assert first.assignment_id and first.assignment_id != second.assignment_id
    assert await handle.query(TaskWorkflow.get_tasks) == ["review", "deploy"]


@pytest.mark.asyncio(loop_scope="module")
async def test_validator_rejects_tasks_past_the_limit(client):
    handle = await client.start_workflow(
        TaskWorkflow.run, id="tasks-py-2", task_queue=TASK_QUEUE
    )
    for i in range(MAX_TASKS):
        await handle.execute_update(TaskWorkflow.assign_task, f"task-{i}")

    with pytest.raises(WorkflowUpdateFailedError) as err:
        await handle.execute_update(TaskWorkflow.assign_task, "one-too-many")

    assert "Task limit reached" in str(err.value.cause)
    assert len(await handle.query(TaskWorkflow.get_tasks)) == MAX_TASKS
