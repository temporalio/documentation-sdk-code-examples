import asyncio
import uuid

import pytest
import pytest_asyncio
from temporalio import activity
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

from shared import TASK_QUEUE, SlidingWindowInput
from workflows import RecordProcessorWorkflow, SlidingWindowWorkflow


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def env():
    async with await WorkflowEnvironment.start_local() as env:
        yield env


@pytest.mark.asyncio(loop_scope="module")
async def test_keeps_at_most_window_size_children_running_across_continue_as_new(env):
    in_flight = 0
    max_in_flight = 0
    processed: list[str] = []

    @activity.defn(name="process_record")
    async def process_record(record_id: str) -> None:
        nonlocal in_flight, max_in_flight
        in_flight += 1
        max_in_flight = max(max_in_flight, in_flight)
        await asyncio.sleep(0.2)
        processed.append(record_id)
        in_flight -= 1

    record_ids = [f"r{i}" for i in range(10)]
    async with Worker(
        env.client,
        task_queue=TASK_QUEUE,
        workflows=[SlidingWindowWorkflow, RecordProcessorWorkflow],
        activities=[process_record],
    ):
        handle = await env.client.start_workflow(
            SlidingWindowWorkflow.run,
            SlidingWindowInput(record_ids=record_ids, window_size=3),
            id=f"sliding-window-py-{uuid.uuid4()}",
            task_queue=TASK_QUEUE,
        )
        assert await handle.result() == 10

        # The parent continued as new, so the run that returned isn't the first one.
        assert (await handle.describe()).run_id != handle.first_execution_run_id

    # Every record was processed exactly once, never more than the window at a time.
    assert sorted(processed) == sorted(record_ids)
    assert max_in_flight == 3


@pytest.mark.asyncio(loop_scope="module")
async def test_child_completes_when_the_parent_is_already_closed(env):
    started = asyncio.Event()
    release = asyncio.Event()

    @activity.defn(name="process_record")
    async def process_record(record_id: str) -> None:
        started.set()
        await release.wait()

    async with Worker(
        env.client,
        task_queue=TASK_QUEUE,
        workflows=[SlidingWindowWorkflow, RecordProcessorWorkflow],
        activities=[process_record],
    ):
        parent_id = f"sliding-window-py-{uuid.uuid4()}"
        parent = await env.client.start_workflow(
            SlidingWindowWorkflow.run,
            SlidingWindowInput(record_ids=["a"], window_size=1),
            id=parent_id,
            task_queue=TASK_QUEUE,
        )
        await started.wait()
        await parent.terminate()
        release.set()

        # The child's signal finds no open parent, and the child ignores that.
        child = env.client.get_workflow_handle(f"{parent_id}/record-a")
        await child.result()


@pytest.mark.asyncio(loop_scope="module")
async def test_counts_every_completion_when_children_finish_quickly(env):
    @activity.defn(name="process_record")
    async def process_record(record_id: str) -> None:
        pass

    async with Worker(
        env.client,
        task_queue=TASK_QUEUE,
        workflows=[SlidingWindowWorkflow, RecordProcessorWorkflow],
        activities=[process_record],
    ):
        # Completion Signals arrive while the parent is starting the next child. The
        # parent must count each one, including any that arrive just before Continue-As-New.
        total = await asyncio.wait_for(
            env.client.execute_workflow(
                SlidingWindowWorkflow.run,
                SlidingWindowInput(record_ids=[f"q{i}" for i in range(30)], window_size=3),
                id=f"sliding-window-py-{uuid.uuid4()}",
                task_queue=TASK_QUEUE,
            ),
            timeout=30,
        )
        assert total == 30
