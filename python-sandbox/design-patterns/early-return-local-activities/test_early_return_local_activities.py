import uuid

import pytest
import pytest_asyncio
from temporalio import activity
from temporalio.api.enums.v1 import EventType
from temporalio.client import (
    WithStartWorkflowOperation,
    WorkflowExecutionStatus,
    WorkflowUpdateFailedError,
    WorkflowUpdateStage,
)
from temporalio.common import WorkflowIDConflictPolicy
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

import activities
from shared import TASK_QUEUE, Transaction, TransactionRequest
from workflows import TransactionWorkflow

calls: list[str] = []


@activity.defn(name="complete_transaction")
async def recording_complete(tx: Transaction) -> None:
    calls.append("complete")
    await activities.complete_transaction(tx)


@activity.defn(name="cancel_transaction")
async def recording_cancel(tx: Transaction) -> None:
    calls.append(f"cancel {tx.status}")


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def env():
    async with await WorkflowEnvironment.start_local() as env:
        yield env


@pytest.fixture(autouse=True)
def clear_calls():
    calls.clear()


def worker(env):
    return Worker(
        env.client,
        task_queue=TASK_QUEUE,
        workflows=[TransactionWorkflow],
        activities=[
            activities.validate_transaction,
            activities.init_transaction,
            recording_complete,
            recording_cancel,
        ],
    )


async def start_transaction(env, req: TransactionRequest, workflow_id: str):
    start_op = WithStartWorkflowOperation(
        TransactionWorkflow.run,
        req,
        id=workflow_id,
        task_queue=TASK_QUEUE,
        id_conflict_policy=WorkflowIDConflictPolicy.FAIL,
    )
    update = await env.client.start_update_with_start_workflow(
        TransactionWorkflow.get_result,
        req,
        wait_for_stage=WorkflowUpdateStage.COMPLETED,
        start_workflow_operation=start_op,
    )
    return await update.result(), await start_op.workflow_handle()


@pytest.mark.asyncio(loop_scope="module")
async def test_returns_after_phase_1_while_phase_2_runs(env):
    async with worker(env):
        tx, handle = await start_transaction(
            env, TransactionRequest(amount=10, currency="USD"), f"tx-py-{uuid.uuid4()}"
        )
        assert tx.id.startswith("tx-") and tx.status == "INITIALIZED"
        # Settlement is still running when the caller gets the transaction.
        assert (await handle.describe()).status == WorkflowExecutionStatus.RUNNING
        await handle.result()
        assert calls == ["complete"]

        events = [e.event_type for e in (await handle.fetch_history()).events]
        update_completed = events.index(EventType.EVENT_TYPE_WORKFLOW_EXECUTION_UPDATE_COMPLETED)
        # Both Phase 1 Local Activities ran, as markers, in the first Workflow Task. That
        # task also scheduled Phase 2 and completed the Update, before Phase 2 finished.
        assert events.count(EventType.EVENT_TYPE_MARKER_RECORDED) == 2
        assert events[:update_completed].count(EventType.EVENT_TYPE_WORKFLOW_TASK_COMPLETED) == 1
        assert update_completed < events.index(EventType.EVENT_TYPE_ACTIVITY_TASK_COMPLETED)


@pytest.mark.asyncio(loop_scope="module")
async def test_failed_validation_fails_the_update_without_compensation(env):
    async with worker(env):
        workflow_id = f"tx-py-{uuid.uuid4()}"
        with pytest.raises(WorkflowUpdateFailedError) as err:
            await start_transaction(env, TransactionRequest(amount=0, currency="USD"), workflow_id)
        assert "invalid amount" in str(err.value.cause)
        await env.client.get_workflow_handle(workflow_id).result()
    # There was no transaction to cancel.
    assert calls == []


@pytest.mark.asyncio(loop_scope="module")
async def test_failed_initialization_fails_the_update_and_cancels(env):
    async with worker(env):
        workflow_id = f"tx-py-{uuid.uuid4()}"
        with pytest.raises(WorkflowUpdateFailedError) as err:
            await start_transaction(env, TransactionRequest(amount=10, currency="XYZ"), workflow_id)
        assert "no ledger for currency XYZ" in str(err.value.cause)
        await env.client.get_workflow_handle(workflow_id).result()
    # The validated transaction is cancelled instead of settled.
    assert calls == ["cancel VALIDATED"]
