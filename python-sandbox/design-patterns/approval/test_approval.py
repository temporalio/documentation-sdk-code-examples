import uuid
from datetime import timedelta

import pytest
import pytest_asyncio
from temporalio import activity
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

from approval_workflow import ApprovalWorkflow
from escalating_workflow import EscalatingApprovalWorkflow
from models import ApprovalData, MultiLevelApprovalData
from multi_level_workflow import MultiLevelApprovalWorkflow

TASK_QUEUE = "approval"
HOUR = 3600
escalation_emails: list[bool] = []


@activity.defn(name="send_escalation_email")
async def recording_send_escalation_email() -> None:
    escalation_emails.append(True)


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def env():
    async with await WorkflowEnvironment.start_time_skipping() as env:
        async with Worker(
            env.client,
            task_queue=TASK_QUEUE,
            workflows=[ApprovalWorkflow, MultiLevelApprovalWorkflow, EscalatingApprovalWorkflow],
            activities=[recording_send_escalation_email],
        ):
            yield env


@pytest.fixture(autouse=True)
def clear_emails():
    escalation_emails.clear()


def approval(decision: str = "APPROVED", approver: str = "alice") -> ApprovalData:
    return ApprovalData(approver=approver, decision=decision, comments="", timestamp=0)


def level(level: str, decision: str = "APPROVED", approver: str = "alice") -> MultiLevelApprovalData:
    return MultiLevelApprovalData(level=level, approver=approver, decision=decision, comments="")


async def start(env, run, *args):
    return await env.client.start_workflow(
        run, args=list(args), id=f"approval-{uuid.uuid4()}", task_queue=TASK_QUEUE
    )


@pytest.mark.asyncio(loop_scope="module")
async def test_approval_before_the_timeout(env):
    handle = await start(env, ApprovalWorkflow.run, "req-1", HOUR)
    await env.sleep(timedelta(minutes=10))
    await handle.signal(ApprovalWorkflow.submit_approval, approval())

    assert await handle.result() == "Request req-1 APPROVED by alice"
    assert await handle.query(ApprovalWorkflow.get_status) == "APPROVED"


@pytest.mark.asyncio(loop_scope="module")
async def test_timeout_without_an_approval(env):
    handle = await start(env, ApprovalWorkflow.run, "req-2", HOUR)

    assert await handle.result() == "Request req-2 timed out"
    assert await handle.query(ApprovalWorkflow.get_status) == "TIMEOUT"


@pytest.mark.asyncio(loop_scope="module")
async def test_multi_level_approves_through_every_level(env):
    handle = await start(env, MultiLevelApprovalWorkflow.run, "req-3", HOUR)
    for lv in ["L1", "L2", "L3"]:
        await handle.signal(MultiLevelApprovalWorkflow.submit_approval, level(lv))

    assert await handle.result() == "Fully approved through all levels"


@pytest.mark.asyncio(loop_scope="module")
async def test_multi_level_stops_at_a_rejection(env):
    handle = await start(env, MultiLevelApprovalWorkflow.run, "req-4", HOUR)
    await handle.signal(MultiLevelApprovalWorkflow.submit_approval, level("L1"))
    await handle.signal(MultiLevelApprovalWorkflow.submit_approval, level("L2", "REJECTED", "bob"))

    assert await handle.result() == "Rejected at L2 by bob"


@pytest.mark.asyncio(loop_scope="module")
async def test_multi_level_times_out_at_the_missing_level(env):
    handle = await start(env, MultiLevelApprovalWorkflow.run, "req-5", HOUR)
    await handle.signal(MultiLevelApprovalWorkflow.submit_approval, level("L1"))
    await handle.signal(MultiLevelApprovalWorkflow.submit_approval, level("L2"))

    assert await handle.result() == "Timeout at L3"


@pytest.mark.asyncio(loop_scope="module")
async def test_approval_in_time_is_not_escalated(env):
    handle = await start(env, EscalatingApprovalWorkflow.run, "req-6", HOUR)
    await handle.signal(EscalatingApprovalWorkflow.submit_approval, approval())

    assert await handle.result() == "APPROVED by alice"
    assert escalation_emails == []


@pytest.mark.asyncio(loop_scope="module")
async def test_late_approval_is_escalated(env):
    handle = await start(env, EscalatingApprovalWorkflow.run, "req-7", HOUR)
    await env.sleep(timedelta(hours=2))
    await handle.signal(EscalatingApprovalWorkflow.submit_approval, approval(approver="manager"))

    assert await handle.result() == "APPROVED by manager (escalated)"
    assert escalation_emails == [True]


@pytest.mark.asyncio(loop_scope="module")
async def test_escalation_times_out(env):
    handle = await start(env, EscalatingApprovalWorkflow.run, "req-8", HOUR)

    assert await handle.result() == "Escalation timeout - auto-rejected"
    assert escalation_emails == [True]
