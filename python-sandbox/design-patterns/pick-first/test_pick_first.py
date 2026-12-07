import asyncio
import uuid

import pytest
import pytest_asyncio
from temporalio import activity
from temporalio.client import WorkflowFailureError
from temporalio.exceptions import ApplicationError
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

import activities
from pick_first_with_cleanup_workflow import PickFirstWithCleanup
from pick_first_workflow import PickFirstWorkflow

TASK_QUEUE = "pick-first-pattern"


class Race:
    """The winner branch returns at once. Every other branch runs the real
    sample_activity, and the branches that handle cancellation are recorded."""

    def __init__(self, winner: str, winner_error: Exception | None = None):
        self.winner = winner
        self.winner_error = winner_error
        self.cancelled: list[str] = []

    def activity(self):
        @activity.defn(name="sample_activity")
        async def sample_activity(branch_id: str) -> str:
            if branch_id == self.winner:
                if self.winner_error:
                    raise self.winner_error
                return f"Branch {branch_id} completed"
            try:
                return await activities.sample_activity(branch_id)
            except asyncio.CancelledError:
                self.cancelled.append(branch_id)
                raise

        return sample_activity


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def env():
    async with await WorkflowEnvironment.start_local() as env:
        yield env


def worker(env, race: Race) -> Worker:
    return Worker(
        env.client,
        task_queue=TASK_QUEUE,
        workflows=[PickFirstWorkflow, PickFirstWithCleanup],
        activities=[race.activity()],
    )


async def wait_for(condition, timeout: float = 15) -> None:
    async with asyncio.timeout(timeout):
        while not condition():
            await asyncio.sleep(0.1)


def new_id() -> str:
    return f"pick-first-{uuid.uuid4()}"


@pytest.mark.asyncio(loop_scope="module")
async def test_returns_first_result_and_cancels_the_other(env):
    race = Race("option1")
    async with worker(env, race):
        result = await env.client.execute_workflow(
            PickFirstWorkflow.run, id=new_id(), task_queue=TASK_QUEUE
        )
        assert result == "Branch option1 completed"
        # The Workflow doesn't wait, so option2 sees its cancellation after the Workflow completes.
        await wait_for(lambda: race.cancelled)
    assert race.cancelled == ["option2"]


@pytest.mark.asyncio(loop_scope="module")
async def test_fails_with_the_winners_error(env):
    race = Race("option2", ApplicationError("option2 failed", non_retryable=True))
    async with worker(env, race):
        with pytest.raises(WorkflowFailureError):
            await env.client.execute_workflow(
                PickFirstWorkflow.run, id=new_id(), task_queue=TASK_QUEUE
            )


@pytest.mark.asyncio(loop_scope="module")
async def test_cleanup_waits_for_the_cancelled_activity(env):
    race = Race("branch2")
    async with worker(env, race):
        result = await env.client.execute_workflow(
            PickFirstWithCleanup.run, id=new_id(), task_queue=TASK_QUEUE
        )
        assert result == "Branch branch2 completed"
        assert race.cancelled == ["branch1"]
