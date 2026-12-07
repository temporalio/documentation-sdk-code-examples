import time
import uuid

import pytest
import pytest_asyncio
from temporalio import activity
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

import activities
import backoff_activities
from process_workflow import ProcessWorkflow
from services import downstream_service
from workflows import ApiWorkflow

TASK_QUEUE = "delayed-retry"
started: list[float] = []


# Wrap the Activities to record when each attempt started, in wall-clock time.
@activity.defn(name="call_api")
async def recorded_call_api(endpoint: str) -> str:
    started.append(time.monotonic())
    return await activities.call_api(endpoint)


@activity.defn(name="process")
async def recorded_process(input: str) -> str:
    started.append(time.monotonic())
    return await backoff_activities.process(input)


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def env():
    # A real dev server, so the delays between attempts can be measured in real time.
    async with await WorkflowEnvironment.start_local() as env:
        async with Worker(
            env.client,
            task_queue=TASK_QUEUE,
            workflows=[ApiWorkflow, ProcessWorkflow],
            activities=[recorded_call_api, recorded_process],
        ):
            yield env


async def run(env, workflow_run, arg: str) -> tuple[str, list[int]]:
    """Runs the Workflow and returns its result and the seconds between attempts."""
    started.clear()
    result = await env.client.execute_workflow(
        workflow_run, arg, id=f"retry-{uuid.uuid4()}", task_queue=TASK_QUEUE
    )
    return result, [round(b - a) for a, b in zip(started, started[1:])]


@pytest.mark.asyncio(loop_scope="module")
async def test_retry_after_header_sets_the_next_retry_delay(env):
    result, delays = await run(env, ApiWorkflow.run, "https://api.example.com/rate-limited/5")

    assert result == "response from https://api.example.com/rate-limited/5"
    assert delays == [5]  # Not the RetryPolicy's 1 second


@pytest.mark.asyncio(loop_scope="module")
async def test_without_the_header_the_retry_policy_interval_applies(env):
    result, delays = await run(env, ApiWorkflow.run, "https://api.example.com/rate-limited")

    assert result == "response from https://api.example.com/rate-limited"
    assert delays == [1]


@pytest.mark.asyncio(loop_scope="module")
async def test_delay_grows_with_the_attempt_number(env):
    downstream_service.failures = 2
    downstream_service.calls = 0
    result, delays = await run(env, ProcessWorkflow.run, "job-1")

    assert result == "processed job-1"
    # 3 seconds after attempt 1, then 6 seconds after attempt 2.
    assert delays == [3, 6]
