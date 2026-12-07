from datetime import timedelta

from temporalio import workflow
from temporalio.common import RetryPolicy

with workflow.unsafe.imports_passed_through():
    from backoff_activities import process


@workflow.defn
class ProcessWorkflow:
    """Runs process with the same RetryPolicy as ApiWorkflow."""

    @workflow.run
    async def run(self, input: str) -> str:
        return await workflow.execute_activity(
            process,
            input,
            start_to_close_timeout=timedelta(seconds=10),
            retry_policy=RetryPolicy(
                initial_interval=timedelta(seconds=1),
                backoff_coefficient=2.0,
                maximum_attempts=10,
            ),
        )
