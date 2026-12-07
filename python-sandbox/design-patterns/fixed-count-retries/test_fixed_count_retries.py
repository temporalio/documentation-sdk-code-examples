import uuid

import pytest
import pytest_asyncio
from temporalio import activity
from temporalio.client import WorkflowFailureError
from temporalio.exceptions import ActivityError, ApplicationError, RetryState
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

from workflows import PaymentWorkflow, WelcomeWorkflow

TASK_QUEUE = "fixed-count-retries"


class Api:
    """Stand-ins for the Activities that fail a set number of times and count attempts."""

    def __init__(self, failures: int) -> None:
        self.failures = failures
        self.attempts = 0

    def activities(self):
        @activity.defn(name="charge_payment_api")
        async def charge_payment_api(order_id: str) -> str:
            return self._call(f"Charged order {order_id}")

        @activity.defn(name="send_welcome_email")
        async def send_welcome_email(user_id: str) -> str:
            return self._call(f"Welcome email sent to {user_id}")

        return [charge_payment_api, send_welcome_email]

    def _call(self, result: str) -> str:
        self.attempts += 1
        if self.attempts <= self.failures:
            raise ApplicationError("API unavailable")
        return result


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def env():
    async with await WorkflowEnvironment.start_time_skipping() as env:
        yield env


async def run(env, workflow_run, arg: str, api: Api):
    async with Worker(
        env.client,
        task_queue=TASK_QUEUE,
        workflows=[PaymentWorkflow, WelcomeWorkflow],
        activities=api.activities(),
    ):
        return await env.client.execute_workflow(
            workflow_run, arg, id=f"retries-{uuid.uuid4()}", task_queue=TASK_QUEUE
        )


@pytest.mark.asyncio(loop_scope="module")
async def test_payment_succeeds_within_the_cap(env):
    api = Api(failures=2)
    assert await run(env, PaymentWorkflow.run, "order-1", api) == "Charged order order-1"
    assert api.attempts == 3


@pytest.mark.asyncio(loop_scope="module")
async def test_payment_stops_after_three_attempts(env):
    api = Api(failures=100)
    with pytest.raises(WorkflowFailureError) as err:
        await run(env, PaymentWorkflow.run, "order-2", api)

    assert api.attempts == 3
    assert isinstance(err.value.cause, ActivityError)
    assert err.value.cause.retry_state == RetryState.MAXIMUM_ATTEMPTS_REACHED


@pytest.mark.asyncio(loop_scope="module")
async def test_welcome_email_is_not_retried(env):
    api = Api(failures=1)
    with pytest.raises(WorkflowFailureError):
        await run(env, WelcomeWorkflow.run, "user-1", api)

    assert api.attempts == 1
