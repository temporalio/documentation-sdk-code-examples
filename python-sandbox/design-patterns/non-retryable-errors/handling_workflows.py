from datetime import timedelta

from temporalio import workflow
from temporalio.common import RetryPolicy

import activities

# @@@SNIPSTART python-pattern-non-retryable-errors-handling
from temporalio.exceptions import ActivityError, ApplicationError


@workflow.defn
class OrderWorkflow:
    @workflow.run
    async def run(self, order_id: str) -> str:
        try:
            return await workflow.execute_activity(
                activities.process_order,
                order_id,
                start_to_close_timeout=timedelta(seconds=10),
                retry_policy=RetryPolicy(
                    non_retryable_error_types=["OrderNotFoundError", "ValidationError"],
                ),
            )
        except ActivityError as e:
            cause = e.__cause__
            if isinstance(cause, ApplicationError):
                if cause.type == "ValidationError":
                    return f"Order rejected: {cause.message}"
                if cause.type == "OrderNotFoundError":
                    return f"Order not found: {cause.message}"
            raise
# @@@SNIPEND
