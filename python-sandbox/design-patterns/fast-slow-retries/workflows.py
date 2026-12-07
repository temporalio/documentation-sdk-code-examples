# @@@SNIPSTART python-pattern-fast-slow-retries-workflow
from datetime import timedelta

from temporalio import workflow
from temporalio.common import RetryPolicy
from temporalio.exceptions import ActivityError

import activities


@workflow.defn
class FastSlowRetryWorkflow:
    @workflow.run
    async def run(self, request: str) -> str:
        # Phase 1: fast retries
        fast_policy = RetryPolicy(
            initial_interval=timedelta(seconds=1),
            backoff_coefficient=1.5,
            maximum_interval=timedelta(seconds=30),
            maximum_attempts=10,
        )
        try:
            return await workflow.execute_activity(
                activities.call_downstream,
                request,
                start_to_close_timeout=timedelta(seconds=30),
                retry_policy=fast_policy,
            )
        except ActivityError:
            workflow.logger.warning(
                "Fast retries exhausted — switching to slow retry phase",
                extra={"request": request},
            )

            # Phase 2: slow retries
            slow_policy = RetryPolicy(
                initial_interval=timedelta(minutes=5),
                backoff_coefficient=1.0,
            )
            return await workflow.execute_activity(
                activities.call_downstream,
                request,
                start_to_close_timeout=timedelta(seconds=30),
                retry_policy=slow_policy,
            )
# @@@SNIPEND
