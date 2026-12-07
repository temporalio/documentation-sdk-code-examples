# @@@SNIPSTART python-pattern-non-retryable-errors-policy-workflow
from datetime import timedelta

from temporalio import workflow
from temporalio.common import RetryPolicy

import activities


@workflow.defn
class OrderWorkflow:
    @workflow.run
    async def run(self, order_id: str) -> str:
        return await workflow.execute_activity(
            activities.process_order,
            order_id,
            start_to_close_timeout=timedelta(seconds=10),
            retry_policy=RetryPolicy(
                non_retryable_error_types=["OrderNotFoundError", "ValidationError"],
            ),
        )
# @@@SNIPEND
