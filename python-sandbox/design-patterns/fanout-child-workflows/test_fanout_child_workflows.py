import pytest
from temporalio import activity
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

from shared import TASK_QUEUE
from workflows import FanOutWorkflow, RecordBatchWorkflow

processed: list[int] = []


@activity.defn(name="process_record")
async def recorded_process_record(index: int) -> None:
    processed.append(index)


async def test_splits_the_records_into_chunks_one_child_per_chunk():
    async with await WorkflowEnvironment.start_local() as env:
        async with Worker(
            env.client,
            task_queue=TASK_QUEUE,
            workflows=[FanOutWorkflow, RecordBatchWorkflow],
            activities=[recorded_process_record],
        ):
            total = await env.client.execute_workflow(
                FanOutWorkflow.run, args=[25, 10], id="fanout-py", task_queue=TASK_QUEUE
            )
            assert total == 25

            # One child per chunk, each with a Workflow ID derived from the parent's and its offset.
            for offset, length in [(0, 10), (10, 10), (20, 5)]:
                child = env.client.get_workflow_handle(f"fanout-py/batch-{offset}")
                assert await child.result() == length

    # Every record was processed exactly once.
    assert sorted(processed) == list(range(25))
