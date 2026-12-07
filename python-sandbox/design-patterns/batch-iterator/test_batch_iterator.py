import uuid

import pytest
import pytest_asyncio
from temporalio import activity
from temporalio.api.enums.v1 import EventType
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

from shared import PAGE_SIZE, TASK_QUEUE, Record
from workflows import BatchIteratorWorkflow


class FakeDataSource:
    def __init__(self, count: int):
        self.records = [Record(id=f"record-{i}") for i in range(count)]
        self.fetched_offsets: list[int] = []
        self.processed: list[str] = []

    @activity.defn(name="fetch_page")
    async def fetch_page(self, offset: int, limit: int) -> list[Record]:
        self.fetched_offsets.append(offset)
        return self.records[offset : offset + limit]

    @activity.defn(name="process_record")
    async def process_record(self, record: Record) -> None:
        self.processed.append(record.id)


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def env():
    async with await WorkflowEnvironment.start_local() as env:
        yield env


async def run_batch(env: WorkflowEnvironment, count: int):
    source = FakeDataSource(count)
    async with Worker(
        env.client,
        task_queue=TASK_QUEUE,
        workflows=[BatchIteratorWorkflow],
        activities=[source.fetch_page, source.process_record],
    ):
        handle = await env.client.start_workflow(
            BatchIteratorWorkflow.run, id=f"batch-iterator-py-{uuid.uuid4()}", task_queue=TASK_QUEUE
        )
        total = await handle.result()
    return source, handle, total


@pytest.mark.asyncio(loop_scope="module")
async def test_processes_one_page_per_run_until_a_short_page(env):
    source, handle, total = await run_batch(env, 250)

    assert total == 250
    # Each run fetched one page, at the offset the previous run passed to Continue-As-New.
    assert source.fetched_offsets == [0, 100, 200]
    # Every record was processed exactly once, in order.
    assert source.processed == [f"record-{i}" for i in range(250)]

    # The first run ended in Continue-As-New, and its history grew with the page size.
    first_run = env.client.get_workflow_handle(handle.id, run_id=handle.first_execution_run_id)
    history = await first_run.fetch_history()
    assert history.events[-1].event_type == EventType.EVENT_TYPE_WORKFLOW_EXECUTION_CONTINUED_AS_NEW
    # Each record processed in sequence adds six events: the Activity's scheduled, started, and
    # completed events, and the Workflow Task that schedules the next Activity.
    assert 6 * PAGE_SIZE < len(history.events) < 7 * PAGE_SIZE


@pytest.mark.asyncio(loop_scope="module")
async def test_stops_on_an_empty_page_when_the_count_is_a_multiple_of_the_page_size(env):
    source, _, total = await run_batch(env, 200)

    assert total == 200
    # The third run fetched an empty page and returned instead of continuing.
    assert source.fetched_offsets == [0, 100, 200]
    assert source.processed == [f"record-{i}" for i in range(200)]
