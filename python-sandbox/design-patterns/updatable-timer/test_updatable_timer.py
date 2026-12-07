import uuid
from datetime import timedelta

import pytest
import pytest_asyncio
from temporalio.client import WorkflowExecutionStatus
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

from approval_workflow import ApprovalWorkflow
from multi_extension_approval_workflow import MultiExtensionApprovalWorkflow

TASK_QUEUE = "updatable-timer"
HOUR = 60 * 60


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def env():
    async with await WorkflowEnvironment.start_time_skipping() as env:
        async with Worker(
            env.client,
            task_queue=TASK_QUEUE,
            workflows=[ApprovalWorkflow, MultiExtensionApprovalWorkflow],
        ):
            yield env


async def now(env: WorkflowEnvironment) -> float:
    return (await env.get_current_time()).timestamp()


async def start(env: WorkflowEnvironment, run, deadline: float):
    return await env.client.start_workflow(
        run, deadline, id=f"timer-{uuid.uuid4()}", task_queue=TASK_QUEUE
    )


@pytest.mark.asyncio(loop_scope="module")
async def test_approval_before_the_deadline(env):
    handle = await start(env, ApprovalWorkflow.run, await now(env) + HOUR)
    await env.sleep(timedelta(minutes=10))
    await handle.signal(ApprovalWorkflow.approve)

    assert await handle.result() == "APPROVED"


@pytest.mark.asyncio(loop_scope="module")
async def test_no_approval_by_the_deadline(env):
    start_time = await now(env)
    handle = await start(env, ApprovalWorkflow.run, start_time + HOUR)

    assert await handle.result() == "REJECTED"
    assert await now(env) - start_time >= HOUR


@pytest.mark.asyncio(loop_scope="module")
async def test_each_extension_moves_the_deadline(env):
    start_time = await now(env)
    handle = await start(env, MultiExtensionApprovalWorkflow.run, start_time + HOUR)
    await env.sleep(timedelta(minutes=30))
    await handle.signal(MultiExtensionApprovalWorkflow.extend_deadline, start_time + 2 * HOUR)
    await env.sleep(timedelta(minutes=60))
    await handle.signal(MultiExtensionApprovalWorkflow.extend_deadline, start_time + 3 * HOUR)
    await env.sleep(timedelta(minutes=60))
    # 2.5 hours in: past both earlier deadlines, but the Workflow is still waiting.
    assert (await handle.describe()).status == WorkflowExecutionStatus.RUNNING

    assert await handle.result() == "REJECTED"
    assert await now(env) - start_time >= 3 * HOUR


@pytest.mark.asyncio(loop_scope="module")
async def test_approval_is_checked_when_the_timer_expires(env):
    start_time = await now(env)
    handle = await start(env, MultiExtensionApprovalWorkflow.run, start_time + HOUR)
    await env.sleep(timedelta(minutes=10))
    await handle.signal(MultiExtensionApprovalWorkflow.approve)

    assert await handle.result() == "APPROVED"
    # The Workflow still waits for the deadline after the approval.
    assert await now(env) - start_time >= HOUR
