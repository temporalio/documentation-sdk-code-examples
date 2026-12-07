import uuid

import pytest
import pytest_asyncio
from temporalio import activity
from temporalio.client import WorkflowExecutionStatus, WorkflowUpdateFailedError
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

import activities
from client import start_transaction
from shared import Transaction, TransactionRequest
from workflow import TransactionWorkflow

calls: list[str] = []


@activity.defn(name="complete_transaction")
async def recording_complete(tx: Transaction) -> None:
    calls.append("complete")
    await activities.complete_transaction(tx)


@activity.defn(name="cancel_transaction")
async def recording_cancel(tx: Transaction | None) -> None:
    calls.append("cancel")


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def env():
    async with await WorkflowEnvironment.start_local() as env:
        async with Worker(
            env.client,
            task_queue="transactions",
            workflows=[TransactionWorkflow],
            activities=[activities.init_transaction, recording_complete, recording_cancel],
        ):
            yield env


@pytest.fixture(autouse=True)
def clear_calls():
    calls.clear()


@pytest.mark.asyncio(loop_scope="module")
async def test_returns_the_transaction_before_the_workflow_completes(env):
    workflow_id = f"transaction-{uuid.uuid4()}"
    tx = await start_transaction(env.client, TransactionRequest(amount=10, currency="USD"), workflow_id)

    assert tx.id.startswith("tx-") and tx.status == "INITIALIZED"
    handle = env.client.get_workflow_handle_for(TransactionWorkflow.run, workflow_id)
    # The completion step is still running when the caller gets the transaction.
    assert (await handle.describe()).status == WorkflowExecutionStatus.RUNNING
    assert await handle.result() == tx
    assert calls == ["complete"]


@pytest.mark.asyncio(loop_scope="module")
async def test_failed_initialization_fails_the_update_and_cancels(env):
    workflow_id = f"transaction-{uuid.uuid4()}"
    with pytest.raises(WorkflowUpdateFailedError) as err:
        await start_transaction(env.client, TransactionRequest(amount=0, currency="USD"), workflow_id)

    assert "invalid amount" in str(err.value.cause)
    handle = env.client.get_workflow_handle_for(TransactionWorkflow.run, workflow_id)
    assert await handle.result() is None
    assert calls == ["cancel"]
