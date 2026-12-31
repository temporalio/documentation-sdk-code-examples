import asyncio
import contextlib
import uuid

import pytest
import pytest_asyncio
from temporalio.api.enums.v1 import TaskQueueType
from temporalio.api.taskqueue.v1 import TaskQueue
from temporalio.api.workflowservice.v1 import DescribeTaskQueueRequest
from temporalio.client import Client
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

from activities import call_api
from downstream_api import downstream_api
from shared import RATE_LIMITED_TASK_QUEUE, WORKFLOW_TASK_QUEUE
from worker import run_worker
from workflows import MyWorkflow

REQUESTS = 20
# With an initial burst of up to one second's worth, 20 requests span about 3 seconds
# at 5 per second or 1 second at 10 per second. The 2-second bound separates those
# rates with headroom for dispatch timing. With 15 requests the expected span sat on
# the 2-second bound, and CI measured 1.68 seconds with the correct cap.
MIN_SPAN = 2.0


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def env():
    async with await WorkflowEnvironment.start_local() as env:
        yield env


async def run_requests(env: WorkflowEnvironment) -> float:
    """Runs REQUESTS Workflows at once and returns the seconds from the first downstream request to the last."""
    downstream_api.request_times.clear()
    async with Worker(env.client, task_queue=WORKFLOW_TASK_QUEUE, workflows=[MyWorkflow]):
        handles = [
            await env.client.start_workflow(
                MyWorkflow.run,
                f"request-{i}",
                id=f"rate-limited-py-{uuid.uuid4()}",
                task_queue=WORKFLOW_TASK_QUEUE,
            )
            for i in range(REQUESTS)
        ]
        results = await asyncio.gather(*(h.result() for h in handles))
    assert sorted(results) == sorted(f"response to request-{i}" for i in range(REQUESTS))
    times = downstream_api.request_times
    assert len(times) == REQUESTS
    return times[-1] - times[0]


@contextlib.asynccontextmanager
async def rate_limited_workers(env: WorkflowEnvironment, count: int):
    # Each Worker gets its own connection, as if it ran in its own process.
    target = env.client.service_client.config.target_host
    clients = [await Client.connect(target, identity=f"rate-limited-worker-{i}") for i in range(count)]
    tasks = [asyncio.create_task(run_worker(client)) for client in clients]
    try:
        await asyncio.sleep(0.5)
        for task in tasks:
            assert not task.done(), task.exception()
        yield
        # Every Worker polled the rate-limited queue.
        described = await env.client.workflow_service.describe_task_queue(
            DescribeTaskQueueRequest(
                namespace=env.client.namespace,
                task_queue=TaskQueue(name=RATE_LIMITED_TASK_QUEUE),
                task_queue_type=TaskQueueType.TASK_QUEUE_TYPE_ACTIVITY,
            )
        )
        identities = {p.identity for p in described.pollers}
        assert {f"rate-limited-worker-{i}" for i in range(count)} <= identities
    finally:
        for task in tasks:
            task.cancel()
        for task in tasks:
            with contextlib.suppress(asyncio.CancelledError):
                await task


@pytest.mark.asyncio(loop_scope="module")
async def test_without_a_cap_the_requests_arrive_at_once(env):
    # Same Activity on a Worker with no throughput cap, for comparison.
    async with Worker(env.client, task_queue=RATE_LIMITED_TASK_QUEUE, activities=[call_api]):
        assert await run_requests(env) < 1.0


@pytest.mark.asyncio(loop_scope="module")
async def test_the_worker_caps_the_downstream_request_rate(env):
    async with rate_limited_workers(env, 1):
        assert await run_requests(env) >= MIN_SPAN


@pytest.mark.asyncio(loop_scope="module")
async def test_two_workers_share_one_limit_for_the_task_queue(env):
    # Each Worker sets 5 per second. The limit applies to the Task Queue, so together
    # they still dispatch 5 per second, not 10.
    async with rate_limited_workers(env, 2):
        assert await run_requests(env) >= MIN_SPAN
