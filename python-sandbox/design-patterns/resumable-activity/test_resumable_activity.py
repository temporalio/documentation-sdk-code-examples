import asyncio
import uuid

import pytest
import pytest_asyncio
from temporalio import activity
from temporalio.client import WorkflowHandle
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

import activities
from shared import TransferInput
from workflows import TRANSFER_STATUS_KEY, TransferWorkflow

TASK_QUEUE = "resumable-activity"
attempted_accounts: list[str] = []


@activity.defn(name="execute_transfer")
async def recorded_execute_transfer(transfer: TransferInput) -> str:
    attempted_accounts.append(transfer.to_account)
    return await activities.execute_transfer(transfer)


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def client():
    # The Workflow sets the TransferStatus Search Attribute, so the server must know it.
    async with await WorkflowEnvironment.start_local(
        dev_server_extra_args=["--search-attribute", "TransferStatus=Keyword"]
    ) as env:
        async with Worker(
            env.client,
            task_queue=TASK_QUEUE,
            workflows=[TransferWorkflow],
            activities=[recorded_execute_transfer],
        ):
            yield env.client


@pytest.fixture(autouse=True)
def clear():
    attempted_accounts.clear()


async def wait_for_status(handle: WorkflowHandle, status: str) -> None:
    async with asyncio.timeout(10):
        while await handle.query(TransferWorkflow.get_status) != status:
            await asyncio.sleep(0.1)


async def start(client) -> WorkflowHandle:
    return await client.start_workflow(
        TransferWorkflow.run,
        TransferInput("account-1", "invalid-account", 500),
        id=f"transfer-{uuid.uuid4()}",
        task_queue=TASK_QUEUE,
    )


@pytest.mark.asyncio(loop_scope="module")
async def test_parks_for_a_correction_then_completes_after_approval(client):
    handle = await start(client)

    await wait_for_status(handle, "AWAITING_CORRECTION")
    # The error is non-retryable, so the Workflow parked after a single attempt.
    assert attempted_accounts == ["invalid-account"]
    description = await handle.describe()
    assert description.typed_search_attributes.get(TRANSFER_STATUS_KEY) == "AWAITING_CORRECTION"

    await handle.signal(TransferWorkflow.retry_with_correction, "account-123")
    await wait_for_status(handle, "AWAITING_APPROVAL")
    assert attempted_accounts == ["invalid-account", "account-123"]

    await handle.signal(TransferWorkflow.approve, True)
    assert await handle.result() == "Transfer of 500.0 to account-123 completed"


@pytest.mark.asyncio(loop_scope="module")
async def test_client_can_reject_the_corrected_transfer(client):
    handle = await start(client)
    await wait_for_status(handle, "AWAITING_CORRECTION")
    await handle.signal(TransferWorkflow.retry_with_correction, "account-123")
    await wait_for_status(handle, "AWAITING_APPROVAL")

    await handle.signal(TransferWorkflow.approve, False)
    assert await handle.result() == "Transfer rejected by client"
    assert await handle.query(TransferWorkflow.get_status) == "REJECTED"
