# @@@SNIPSTART python-pattern-polling-frequent-workflow
from datetime import timedelta

from temporalio import workflow

with workflow.unsafe.imports_passed_through():
    from frequent_activities import do_poll


@workflow.defn
class FrequentPollingWorkflow:
    @workflow.run
    async def run(self) -> str:
        return await workflow.execute_activity(
            do_poll,
            start_to_close_timeout=timedelta(seconds=60),
            heartbeat_timeout=timedelta(seconds=2),
        )
# @@@SNIPEND
