import uuid

import pytest
import pytest_asyncio
from temporalio.client import Client, WorkflowHandle
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

from activities import settle_transaction, validate_transaction
from shared import TASK_QUEUE, TransactionRequest
from starter import run_transaction
from workflows import TransactionWorkflow


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def env():
    async with await WorkflowEnvironment.start_local() as env:
        yield env


async def started_eagerly(handle: WorkflowHandle) -> bool:
    history = await handle.fetch_history()
    return history.events[0].workflow_execution_started_event_attributes.eager_execution_accepted


@pytest.mark.asyncio(loop_scope="module")
async def test_starter_runs_the_first_workflow_task_eagerly(env):
    result = await run_transaction(env.client)
    assert result.id.startswith("tx-") and result.status == "SETTLED"

    # The server handed the first Workflow Task to the starter's own Worker.
    assert await started_eagerly(env.client.get_workflow_handle("eager-workflow-start-demo"))


@pytest.mark.asyncio(loop_scope="module")
async def test_a_worker_on_another_client_gets_no_eager_task(env):
    # The Worker and the starter use separate clients, as in separate processes.
    starter_client = await Client.connect(env.client.service_client.config.target_host)
    async with Worker(
        env.client,
        task_queue=TASK_QUEUE,
        workflows=[TransactionWorkflow],
        activities=[validate_transaction, settle_transaction],
    ):
        handle = await starter_client.start_workflow(
            TransactionWorkflow.run,
            TransactionRequest(amount=100.00, currency="USD"),
            id=f"eager-py-{uuid.uuid4()}",
            task_queue=TASK_QUEUE,
            request_eager_start=True,
        )
        # The start falls back to normal dispatch and still completes.
        assert (await handle.result()).status == "SETTLED"
    assert not await started_eagerly(handle)
