import pytest
import pytest_asyncio
from temporalio.api.enums.v1 import EventType
from temporalio.client import Client
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

from activities import TOTAL_RECORDS, fetch_batch, process
from data_processor_with_suggestion_workflow import DataProcessorWithSuggestionWorkflow
from data_processor_workflow import DataProcessorWorkflow

TASK_QUEUE = "continue-as-new"


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def client():
    # The dev server suggests Continue-As-New after 100 history events, so the
    # suggestion example continues as new partway through a batch.
    async with await WorkflowEnvironment.start_local(
        dev_server_extra_args=[
            "--dynamic-config-value",
            "limit.historyCount.suggestContinueAsNew=100",
        ]
    ) as env:
        async with Worker(
            env.client,
            task_queue=TASK_QUEUE,
            workflows=[DataProcessorWorkflow, DataProcessorWithSuggestionWorkflow],
            activities=[fetch_batch, process],
        ):
            yield env.client


async def execute(client: Client, workflow_id: str, run) -> tuple[int, int]:
    """Runs the Workflow and returns its result and how many runs it took,
    following each run's Continue-As-New event to the next."""
    handle = await client.start_workflow(run, args=[""], id=workflow_id, task_queue=TASK_QUEUE)
    total = await handle.result()

    runs = 1
    run_id = handle.first_execution_run_id
    while True:
        history = await client.get_workflow_handle(workflow_id, run_id=run_id).fetch_history()
        last = history.events[-1]
        if last.event_type != EventType.EVENT_TYPE_WORKFLOW_EXECUTION_CONTINUED_AS_NEW:
            return total, runs
        run_id = last.workflow_execution_continued_as_new_event_attributes.new_execution_run_id
        runs += 1


@pytest.mark.asyncio(loop_scope="module")
async def test_full_batches_continue_as_new_until_the_data_runs_out(client):
    total, runs = await execute(client, "data-py-batch", DataProcessorWorkflow.run)
    assert total == TOTAL_RECORDS
    assert runs == 3  # 100 + 100 + 50 records


@pytest.mark.asyncio(loop_scope="module")
async def test_suggestion_continues_as_new_without_losing_records(client):
    total, runs = await execute(
        client, "data-py-suggested", DataProcessorWithSuggestionWorkflow.run
    )
    assert total == TOTAL_RECORDS
    assert runs > 1
