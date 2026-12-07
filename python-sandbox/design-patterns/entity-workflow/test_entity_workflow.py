import asyncio
import uuid

import pytest
import pytest_asyncio
from temporalio.client import (
    Client,
    WorkflowExecutionStatus,
    WorkflowUpdateFailedError,
)
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

from activities import validate_profile
from shared import ProfileData
from workflows import UserAccountInput, UserAccountWorkflow

TASK_QUEUE = "entity-workflow"


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def env():
    # The dev server suggests Continue-As-New after 30 history events, so the
    # tests can watch the entity carry its state into a new run.
    async with await WorkflowEnvironment.start_local(
        dev_server_extra_args=[
            "--dynamic-config-value",
            "limit.historyCount.suggestContinueAsNew=30",
        ]
    ) as env:
        yield env


def worker(client: Client) -> Worker:
    return Worker(
        client,
        task_queue=TASK_QUEUE,
        workflows=[UserAccountWorkflow],
        activities=[validate_profile],
    )


async def start(client: Client, user_id: str):
    return await client.start_workflow(
        UserAccountWorkflow.run,
        UserAccountInput(user_id=user_id),
        id=user_id,
        task_queue=TASK_QUEUE,
    )


@pytest.mark.asyncio(loop_scope="module")
async def test_updates_change_the_entity_and_delete_completes_it(env):
    async with worker(env.client):
        handle = await start(env.client, "user-py-1")
        profile = ProfileData(name="Ada", email="ada@example.com")

        await handle.execute_update(UserAccountWorkflow.update_profile, profile)
        assert (await handle.query(UserAccountWorkflow.get_state)).profile == profile

        with pytest.raises(WorkflowUpdateFailedError):
            await handle.execute_update(
                UserAccountWorkflow.update_profile, ProfileData(name="Ada", email="nope")
            )
        assert (await handle.query(UserAccountWorkflow.get_state)).profile == profile

        await handle.execute_update(UserAccountWorkflow.suspend)
        assert (await handle.query(UserAccountWorkflow.get_state)).status == "SUSPENDED"
        await handle.execute_update(UserAccountWorkflow.reactivate)
        assert (await handle.query(UserAccountWorkflow.get_state)).status == "ACTIVE"

        await handle.signal(UserAccountWorkflow.delete)
        await handle.result()
        assert (await handle.query(UserAccountWorkflow.get_state)).status == "DELETED"


@pytest.mark.asyncio(loop_scope="module")
async def test_update_after_delete_fails_the_update(env):
    # No Worker yet, so the delete Signal and the Update reach the Workflow in
    # the same Workflow Task, and the Update handler sees deleted = True.
    handle = await start(env.client, "user-py-2")
    await handle.signal(UserAccountWorkflow.delete)
    update = asyncio.create_task(
        handle.execute_update(
            UserAccountWorkflow.update_profile,
            ProfileData(name="Ada", email="ada@example.com"),
        )
    )
    await asyncio.sleep(1)

    async with worker(env.client):
        with pytest.raises(WorkflowUpdateFailedError) as err:
            await asyncio.wait_for(update, timeout=15)
        assert "User account is deleted" in str(err.value.cause)
        await handle.result()


@pytest.mark.asyncio(loop_scope="module")
async def test_continue_as_new_carries_state_into_the_next_run(env):
    async with worker(env.client):
        handle = await start(env.client, "user-py-3")
        first_run = (await handle.describe()).run_id
        created_at = (await handle.query(UserAccountWorkflow.get_state)).created_at

        # Each Update adds history events. Keep going until the server suggests Continue-As-New.
        latest_handle = env.client.get_workflow_handle_for(UserAccountWorkflow.run, "user-py-3")
        for _ in range(30):
            latest = f"ada-{uuid.uuid4()}@example.com"
            await latest_handle.execute_update(
                UserAccountWorkflow.update_profile, ProfileData(name="Ada", email=latest)
            )
            if (await latest_handle.describe()).run_id != first_run:
                break
        else:
            pytest.fail("the Workflow never continued as new")

        old = await env.client.get_workflow_handle("user-py-3", run_id=first_run).describe()
        assert old.status == WorkflowExecutionStatus.CONTINUED_AS_NEW

        state = await latest_handle.query(UserAccountWorkflow.get_state)
        assert state.profile.email == latest
        assert state.status == "ACTIVE"
        assert state.created_at == created_at
