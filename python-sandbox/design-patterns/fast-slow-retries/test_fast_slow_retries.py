import uuid

import pytest
import pytest_asyncio
from temporalio import activity
from temporalio.exceptions import ApplicationError
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

from workflows import FastSlowRetryWorkflow

TASK_QUEUE = "fast-slow-retries"


class Downstream:
    """A downstream stand-in that fails a set number of times and records each attempt number."""

    def __init__(self, failures: int) -> None:
        self.failures = failures
        self.calls = 0
        self.attempts: list[int] = []

    def activity(self):
        @activity.defn(name="call_downstream")
        async def call_downstream(request: str) -> str:
            self.calls += 1
            self.attempts.append(activity.info().attempt)
            if self.calls <= self.failures:
                raise ApplicationError("downstream unavailable")
            return f"Handled {request}"

        return call_downstream


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def env():
    async with await WorkflowEnvironment.start_time_skipping() as env:
        yield env


async def run(env, downstream: Downstream) -> str:
    async with Worker(
        env.client,
        task_queue=TASK_QUEUE,
        workflows=[FastSlowRetryWorkflow],
        activities=[downstream.activity()],
    ):
        return await env.client.execute_workflow(
            FastSlowRetryWorkflow.run, "req-1", id=f"retry-{uuid.uuid4()}", task_queue=TASK_QUEUE
        )


@pytest.mark.asyncio(loop_scope="module")
async def test_transient_errors_recover_in_the_fast_phase(env):
    downstream = Downstream(failures=3)
    assert await run(env, downstream) == "Handled req-1"
    assert downstream.attempts == [1, 2, 3, 4]


@pytest.mark.asyncio(loop_scope="module")
async def test_exhausted_fast_phase_switches_to_slow_retries(env):
    downstream = Downstream(failures=12)
    assert await run(env, downstream) == "Handled req-1"
    # Ten fast attempts, then a new Activity whose third attempt succeeds.
    assert downstream.attempts == list(range(1, 11)) + [1, 2, 3]
