# @@@SNIPSTART python-pattern-polling-infrequent-workflow
from datetime import timedelta

from temporalio import workflow
from temporalio.common import RetryPolicy

with workflow.unsafe.imports_passed_through():
    from infrequent_activities import do_poll


@workflow.defn
class InfrequentPollingWorkflow:
    @workflow.run
    async def run(self) -> str:
        return await workflow.execute_activity(
            do_poll,
            start_to_close_timeout=timedelta(seconds=2),
            retry_policy=RetryPolicy(
                backoff_coefficient=1,
                initial_interval=timedelta(seconds=60),
            ),
        )
# @@@SNIPEND
