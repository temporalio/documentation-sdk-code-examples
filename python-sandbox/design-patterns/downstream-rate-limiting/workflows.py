# @@@SNIPSTART python-pattern-downstream-rate-limiting-workflow
from datetime import timedelta

from temporalio import workflow

with workflow.unsafe.imports_passed_through():
    from activities import call_api


@workflow.defn
class MyWorkflow:
    @workflow.run
    async def run(self, input: str) -> str:
        return await workflow.execute_activity(
            call_api,
            input,
            task_queue="rate-limited-tq",
            start_to_close_timeout=timedelta(seconds=30),
        )
# @@@SNIPEND
