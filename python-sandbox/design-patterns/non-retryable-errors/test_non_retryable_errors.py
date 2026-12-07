import uuid

import pytest
import pytest_asyncio
from temporalio.client import WorkflowFailureError
from temporalio.exceptions import ActivityError, ApplicationError
from temporalio.testing import ActivityEnvironment, WorkflowEnvironment
from temporalio.worker import Worker

import activities
import handling_workflows
import throw_site_activities
import workflows
from orders_api import http_client


@pytest.fixture(autouse=True)
def reset_requests():
    http_client.requests.clear()


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def env():
    async with await WorkflowEnvironment.start_time_skipping() as env:
        yield env


async def run(env, workflow_cls, order_id: str) -> str:
    # Both modules define an OrderWorkflow, so each run gets its own Task Queue.
    task_queue = f"orders-{uuid.uuid4()}"
    async with Worker(
        env.client, task_queue=task_queue, workflows=[workflow_cls], activities=[activities.process_order]
    ):
        return await env.client.execute_workflow(
            workflow_cls.run, order_id, id=f"order-{uuid.uuid4()}", task_queue=task_queue
        )


@pytest.mark.parametrize(
    "order_id, error_type",
    [("missing", "OrderNotFoundError"), ("invalid", "ValidationError")],
)
async def test_throw_site_marks_permanent_errors_non_retryable(order_id, error_type):
    with pytest.raises(ApplicationError) as err:
        await ActivityEnvironment().run(throw_site_activities.process_order, order_id)

    assert err.value.type == error_type
    assert err.value.non_retryable


@pytest.mark.asyncio(loop_scope="module")
async def test_retry_policy_stops_on_listed_types(env):
    with pytest.raises(WorkflowFailureError) as err:
        await run(env, workflows.OrderWorkflow, "missing")

    assert isinstance(err.value.cause, ActivityError)
    assert err.value.cause.cause.type == "OrderNotFoundError"
    assert http_client.requests == ["/orders/missing/process"]  # One attempt


@pytest.mark.asyncio(loop_scope="module")
async def test_retry_policy_still_retries_other_errors(env):
    assert await run(env, workflows.OrderWorkflow, "flaky") == "conf-flaky"
    assert len(http_client.requests) == 2


@pytest.mark.asyncio(loop_scope="module")
@pytest.mark.parametrize(
    "order_id, expected",
    [
        ("invalid", "Order rejected: Order invalid rejected: quantity must be positive"),
        ("missing", "Order not found: Order missing not found"),
        ("ok", "conf-ok"),
    ],
)
async def test_workflow_handles_each_error_type(env, order_id, expected):
    assert await run(env, handling_workflows.OrderWorkflow, order_id) == expected
