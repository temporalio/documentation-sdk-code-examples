import uuid
from datetime import timedelta

import pytest
import pytest_asyncio
from temporalio import activity
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

import frequent_activities
import infrequent_activities
import periodic_activities
from frequent_workflows import FrequentPollingWorkflow
from infrequent_workflows import InfrequentPollingWorkflow
from periodic_workflows import PeriodicPollingWorkflow, PollingChildWorkflow
from service import external_service


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def env():
    async with await WorkflowEnvironment.start_time_skipping() as env:
        yield env


class Counting:
    """Counts Activity attempts, including retries, by wrapping a do_poll Activity."""

    def __init__(self, do_poll) -> None:
        self.attempts = 0

        @activity.defn(name="do_poll")
        async def counted() -> str:
            self.attempts += 1
            return await do_poll()

        self.activity = counted


def worker(env: WorkflowEnvironment, task_queue: str, workflows, activities) -> Worker:
    # Each strategy defines its own do_poll, so each gets its own Worker and Task Queue.
    return Worker(env.client, task_queue=task_queue, workflows=workflows, activities=activities)


@pytest.mark.asyncio(loop_scope="module")
async def test_frequent_polling_loops_inside_one_activity_attempt(env):
    external_service.reset(3)
    counting = Counting(frequent_activities.do_poll)
    async with worker(env, "polling-frequent", [FrequentPollingWorkflow], [counting.activity]):
        result = await env.client.execute_workflow(
            FrequentPollingWorkflow.run, id=f"poll-{uuid.uuid4()}", task_queue="polling-frequent"
        )

    assert result == "COMPLETED"
    assert external_service.calls == 3
    assert counting.attempts == 1


@pytest.mark.asyncio(loop_scope="module")
async def test_infrequent_polling_checks_once_per_retry_attempt(env):
    external_service.reset(3)
    counting = Counting(infrequent_activities.do_poll)
    start = await env.get_current_time()
    async with worker(env, "polling-infrequent", [InfrequentPollingWorkflow], [counting.activity]):
        result = await env.client.execute_workflow(
            InfrequentPollingWorkflow.run, id=f"poll-{uuid.uuid4()}", task_queue="polling-infrequent"
        )

    assert result == "COMPLETED"
    assert counting.attempts == 3
    # Two 60-second retry intervals.
    assert await env.get_current_time() - start >= timedelta(minutes=2)


@pytest.mark.asyncio(loop_scope="module")
async def test_periodic_child_continues_as_new_after_ten_attempts(env):
    external_service.reset(12)
    async with worker(
        env,
        "polling-periodic",
        [PeriodicPollingWorkflow, PollingChildWorkflow],
        [periodic_activities.do_poll],
    ):
        result = await env.client.execute_workflow(
            PeriodicPollingWorkflow.run, id=f"poll-{uuid.uuid4()}", task_queue="polling-periodic"
        )
        # The child's last run was started by Continue-As-New from an earlier run.
        history = await env.client.get_workflow_handle("ChildWorkflowPoll").fetch_history()
        started = history.events[0].workflow_execution_started_event_attributes

    assert result == "COMPLETED"
    assert external_service.calls == 12
    assert started.continued_execution_run_id
