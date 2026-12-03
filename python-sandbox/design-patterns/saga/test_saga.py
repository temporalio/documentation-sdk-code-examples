import asyncio
import uuid

import pytest
from temporalio import activity
from temporalio.client import WorkflowFailureError
from temporalio.exceptions import ApplicationError, CancelledError
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

from shared import OpenAccountRequest
from workflows import OpenAccountWorkflow

STEPS = [
    "create_account",
    "add_address",
    "add_client",
    "add_bank_account",
    "clear_postal_addresses",
    "remove_client",
    "disconnect_bank_accounts",
]

REQ = OpenAccountRequest(
    account_id="acct-1",
    address="1 Main St",
    client_email="client@example.com",
    bank_account_id="bank-1",
)


def recording_activities(calls, fail_on=(), hold=None, started=None):
    """Stand-ins for every Activity that record their name.

    Steps named in fail_on fail. The step named in hold waits until it's
    canceled, and sets started when it begins.
    """

    def make(name):
        @activity.defn(name=name)
        async def step(req: OpenAccountRequest) -> None:
            calls.append(name)
            if name in fail_on:
                raise ApplicationError(f"{name} failed", non_retryable=True)
            if name == hold:
                started.set()
                while True:
                    await asyncio.sleep(0.1)
                    activity.heartbeat()

        return step

    return [make(name) for name in STEPS]


@pytest.fixture
async def env():
    async with await WorkflowEnvironment.start_local() as env:
        yield env


async def start(env, activities):
    task_queue = str(uuid.uuid4())
    worker = Worker(
        env.client,
        task_queue=task_queue,
        workflows=[OpenAccountWorkflow],
        activities=activities,
    )
    handle = await env.client.start_workflow(
        OpenAccountWorkflow.run, REQ, id=str(uuid.uuid4()), task_queue=task_queue
    )
    return worker, handle


async def test_completes_when_every_step_succeeds(env):
    calls = []
    worker, handle = await start(env, recording_activities(calls))
    async with worker:
        assert await handle.result() == "Account acct-1 opened"
    assert calls == ["create_account", "add_address", "add_client", "add_bank_account"]


async def test_compensates_in_reverse_order_and_reraises(env):
    calls = []
    worker, handle = await start(env, recording_activities(calls, fail_on={"add_bank_account"}))
    async with worker:
        with pytest.raises(WorkflowFailureError) as err:
            await handle.result()
    assert err.value.cause.cause.message == "add_bank_account failed"
    assert calls == [
        "create_account",
        "add_address",
        "add_client",
        "add_bank_account",
        "disconnect_bank_accounts",
        "remove_client",
        "clear_postal_addresses",
    ]


async def test_runs_only_compensations_registered_before_the_failure(env):
    calls = []
    worker, handle = await start(env, recording_activities(calls, fail_on={"add_client"}))
    async with worker:
        with pytest.raises(WorkflowFailureError):
            await handle.result()
    assert calls == [
        "create_account",
        "add_address",
        "add_client",
        "remove_client",
        "clear_postal_addresses",
    ]


async def test_keeps_compensating_when_a_compensation_fails(env):
    calls = []
    worker, handle = await start(
        env, recording_activities(calls, fail_on={"add_bank_account", "remove_client"})
    )
    async with worker:
        with pytest.raises(WorkflowFailureError) as err:
            await handle.result()
    assert err.value.cause.cause.message == "add_bank_account failed"
    assert calls[-3:] == ["disconnect_bank_accounts", "remove_client", "clear_postal_addresses"]


async def test_compensates_when_the_workflow_is_canceled(env):
    calls = []
    started = asyncio.Event()
    worker, handle = await start(
        env, recording_activities(calls, hold="add_bank_account", started=started)
    )
    async with worker:
        await started.wait()
        await handle.cancel()
        with pytest.raises(WorkflowFailureError) as err:
            await handle.result()
    assert isinstance(err.value.cause, CancelledError)
    assert calls == [
        "create_account",
        "add_address",
        "add_client",
        "add_bank_account",
        "disconnect_bank_accounts",
        "remove_client",
        "clear_postal_addresses",
    ]
