import asyncio
import uuid

import pytest
import pytest_asyncio
from temporalio import activity
from temporalio.client import Client, WorkflowFailureError
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

import activities
from batch_workflow import BatchWorkflow
from parallel_workflow import ParallelWorkflow
from resilient_workflow import ResilientParallelWorkflow

TASK_QUEUE = "parallel-execution-pattern"


class Concurrency:
    """Wraps the process Activity and records the most Activities running at once."""

    def __init__(self):
        self.in_flight = 0
        self.max = 0

    def activity(self):
        @activity.defn(name="process")
        async def process(item: str) -> str:
            self.in_flight += 1
            self.max = max(self.max, self.in_flight)
            await asyncio.sleep(0.2)
            self.in_flight -= 1
            return await activities.process(item)

        return process


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def env():
    async with await WorkflowEnvironment.start_local() as env:
        yield env


@pytest_asyncio.fixture(loop_scope="module")
async def worker(env):
    concurrency = Concurrency()
    async with Worker(
        env.client,
        task_queue=TASK_QUEUE,
        workflows=[ParallelWorkflow, BatchWorkflow, ResilientParallelWorkflow],
        activities=[concurrency.activity()],
    ):
        yield env.client, concurrency


def new_id() -> str:
    return f"parallel-pattern-{uuid.uuid4()}"


@pytest.mark.asyncio(loop_scope="module")
async def test_parallel_runs_every_activity_at_once(worker):
    client, concurrency = worker
    results = await client.execute_workflow(
        ParallelWorkflow.run, ["a", "b", "c", "d"], id=new_id(), task_queue=TASK_QUEUE
    )
    assert results == ["processed a", "processed b", "processed c", "processed d"]
    assert concurrency.max == 4


@pytest.mark.asyncio(loop_scope="module")
async def test_parallel_fails_when_any_activity_fails(worker):
    client, _ = worker
    with pytest.raises(WorkflowFailureError):
        await client.execute_workflow(
            ParallelWorkflow.run, ["a", "invalid-b"], id=new_id(), task_queue=TASK_QUEUE
        )


@pytest.mark.asyncio(loop_scope="module")
async def test_batch_never_exceeds_max_parallel(worker):
    client, concurrency = worker
    results = await client.execute_workflow(
        BatchWorkflow.run,
        args=[["a", "b", "c", "d", "e"], 2],
        id=new_id(),
        task_queue=TASK_QUEUE,
    )
    assert results == [f"processed {x}" for x in "abcde"]
    assert concurrency.max == 2


@pytest.mark.asyncio(loop_scope="module")
async def test_error_handling_returns_partial_results(worker):
    client, _ = worker
    results = await client.execute_workflow(
        ResilientParallelWorkflow.run,
        ["a", "invalid-b", "c"],
        id=new_id(),
        task_queue=TASK_QUEUE,
    )
    assert [r.item for r in results] == ["a", "invalid-b", "c"]
    assert results[0].output == "processed a" and results[0].error is None
    assert results[1].output is None and results[1].error == "Activity task failed"
    assert results[2].output == "processed c" and results[2].error is None
