import uuid

import pytest
import pytest_asyncio
from temporalio import activity
from temporalio.client import WorkflowFailureError
from temporalio.exceptions import ActivityError, ApplicationError, RetryState
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

from workflows import PaymentAuthWorkflow, ShortSlaPaymentAuthWorkflow

TASK_QUEUE = "fixed-wall-time-retries"


class Processor:
    """A stand-in payment processor that fails a set number of times and counts attempts."""

    def __init__(self, failures: int) -> None:
        self.failures = failures
        self.attempts = 0

    def activity(self):
        @activity.defn(name="authorize_transaction")
        async def authorize_transaction(transaction_id: str) -> str:
            self.attempts += 1
            if self.attempts <= self.failures:
                raise ApplicationError("processor unavailable")
            return f"Authorized {transaction_id}"

        return authorize_transaction


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def env():
    async with await WorkflowEnvironment.start_time_skipping() as env:
        yield env


async def run(env, workflow_run, processor: Processor):
    async with Worker(
        env.client,
        task_queue=TASK_QUEUE,
        workflows=[PaymentAuthWorkflow, ShortSlaPaymentAuthWorkflow],
        activities=[processor.activity()],
    ):
        return await env.client.execute_workflow(
            workflow_run, "tx-1", id=f"auth-{uuid.uuid4()}", task_queue=TASK_QUEUE
        )


def assert_sla_breached(err: WorkflowFailureError) -> None:
    # The server stops when the next retry can't start before the deadline, so the
    # cause is the last attempt's error and the retry state records the timeout.
    assert isinstance(err.cause, ActivityError)
    assert err.cause.retry_state == RetryState.TIMEOUT
    assert isinstance(err.cause.cause, ApplicationError)


@pytest.mark.asyncio(loop_scope="module")
async def test_retries_until_success_within_the_budget(env):
    processor = Processor(failures=2)
    assert await run(env, PaymentAuthWorkflow.run, processor) == "Authorized tx-1"
    assert processor.attempts == 3


@pytest.mark.asyncio(loop_scope="module")
async def test_stops_retrying_when_the_two_minute_budget_runs_out(env):
    processor = Processor(failures=1000)
    with pytest.raises(WorkflowFailureError) as err:
        await run(env, PaymentAuthWorkflow.run, processor)

    assert_sla_breached(err.value)
    # Backoff of 5s, 7.5s, 11.25s... leaves room for several attempts in 2 minutes, not unlimited ones.
    assert 2 < processor.attempts < 20


@pytest.mark.asyncio(loop_scope="module")
async def test_short_sla_without_a_per_attempt_timeout(env):
    processor = Processor(failures=1000)
    with pytest.raises(WorkflowFailureError) as err:
        await run(env, ShortSlaPaymentAuthWorkflow.run, processor)

    assert_sla_breached(err.value)
    assert 2 < processor.attempts < 20
