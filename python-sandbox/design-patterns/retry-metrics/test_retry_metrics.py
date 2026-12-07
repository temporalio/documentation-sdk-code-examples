import dataclasses
import uuid

import pytest
import pytest_asyncio
from temporalio.runtime import MetricBuffer, Runtime, TelemetryConfig
from temporalio.testing import ActivityEnvironment, WorkflowEnvironment
from temporalio.worker import Worker

import activities
import tagged_activities
from downstream_service import downstream
from workflows import MonitoredRetryWorkflow

# A runtime that buffers metrics in memory, so tests can read what the Activities emit.
buffer = MetricBuffer(1000)
runtime = Runtime(telemetry=TelemetryConfig(metrics=buffer))


def counter_increments(name: str) -> list[dict]:
    """The attributes of each increment of the named counter since the last call."""
    return [
        dict(update.attributes)
        for update in buffer.retrieve_updates()
        if update.metric.name == name
        for _ in range(int(update.value))
    ]


@pytest.fixture(autouse=True)
def reset():
    buffer.retrieve_updates()
    downstream.calls = 0
    downstream.failures = 0


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def env():
    async with await WorkflowEnvironment.start_time_skipping(runtime=runtime) as env:
        async with Worker(
            env.client,
            task_queue="retry-metrics",
            workflows=[MonitoredRetryWorkflow],
            activities=[activities.call_downstream_service],
        ):
            yield env


@pytest.mark.asyncio(loop_scope="module")
async def test_counter_increments_on_each_attempt_past_the_threshold(env):
    downstream.failures = 7  # Attempts 1-7 fail, attempt 8 succeeds
    result = await env.client.execute_workflow(
        MonitoredRetryWorkflow.run,
        "/payments",
        id=f"metrics-{uuid.uuid4()}",
        task_queue="retry-metrics",
    )

    assert result == "response from /payments"
    # Attempts 6, 7, and 8 are past the threshold of 5.
    assert len(counter_increments("high_activity_error_count")) == 3


def environment(attempt: int) -> ActivityEnvironment:
    env = ActivityEnvironment()
    env.info = dataclasses.replace(env.info, attempt=attempt, activity_type="call_downstream_service")
    env.metric_meter = runtime.metric_meter
    return env


async def test_no_counter_at_or_below_the_threshold():
    await environment(attempt=5).run(activities.call_downstream_service, "/payments")
    assert counter_increments("high_activity_error_count") == []


async def test_tags_identify_the_activity_and_endpoint():
    await environment(attempt=6).run(tagged_activities.call_downstream_service_with_tags, "/payments")

    [attributes] = counter_increments("high_activity_error_count")
    assert attributes["activity_type"] == "call_downstream_service"
    assert attributes["endpoint"] == "/payments"
