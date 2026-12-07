# @@@SNIPSTART python-pattern-fixed-wall-time-retries-sla
from datetime import timedelta

from temporalio import workflow
from temporalio.common import RetryPolicy
from temporalio.exceptions import ActivityError, RetryState

import activities


@workflow.defn
class PaymentAuthWorkflow:
    @workflow.run
    async def run(self, transaction_id: str) -> str:
        try:
            return await workflow.execute_activity(
                activities.authorize_transaction,
                transaction_id,
                schedule_to_close_timeout=timedelta(minutes=2),  # total budget
                start_to_close_timeout=timedelta(seconds=30),  # per attempt
                retry_policy=RetryPolicy(
                    initial_interval=timedelta(seconds=5),
                    backoff_coefficient=1.5,
                    maximum_interval=timedelta(seconds=30),
                ),
            )
        except ActivityError as e:
            # TIMEOUT means the budget ran out, whether an attempt was still running
            # or the next retry couldn't start in time. Only the first case has a
            # schedule-to-close TimeoutError as its cause.
            if e.retry_state == RetryState.TIMEOUT:
                workflow.logger.error(
                    "Authorization failed — 2-minute SLA breached",
                    extra={"transaction_id": transaction_id},
                )
            raise
# @@@SNIPEND


@workflow.defn
class ShortSlaPaymentAuthWorkflow:
    @workflow.run
    async def run(self, transaction_id: str) -> str:
        # @@@SNIPSTART python-pattern-fixed-wall-time-retries-short-sla
        result = await workflow.execute_activity(
            activities.authorize_transaction,
            transaction_id,
            schedule_to_close_timeout=timedelta(seconds=30),
            retry_policy=RetryPolicy(
                initial_interval=timedelta(seconds=3),
                backoff_coefficient=1.5,
            ),
        )
        # @@@SNIPEND
        return result
