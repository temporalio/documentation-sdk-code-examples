from datetime import timedelta

from temporalio import workflow

with workflow.unsafe.imports_passed_through():
    from async_completion_activities import submit_job
    from shared import JobInput


@workflow.defn
class JobWorkflow:
    """Runs submit_job and returns whatever the callback completes it with."""

    @workflow.run
    async def run(self, input: JobInput) -> str:
        return await workflow.execute_activity(
            submit_job, input, start_to_close_timeout=timedelta(hours=1)
        )
