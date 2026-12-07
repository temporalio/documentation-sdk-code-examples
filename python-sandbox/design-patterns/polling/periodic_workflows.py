# @@@SNIPSTART python-pattern-polling-periodic-child
from datetime import timedelta

from temporalio import workflow

with workflow.unsafe.imports_passed_through():
    from periodic_activities import do_poll


@workflow.defn
class PollingChildWorkflow:
    @workflow.run
    async def run(self, polling_interval_seconds: int) -> str:
        max_attempts = 10

        for _ in range(max_attempts):
            result = await workflow.execute_activity(
                do_poll,
                start_to_close_timeout=timedelta(seconds=10),
            )

            if result == "COMPLETED":
                return result

            await workflow.sleep(polling_interval_seconds)

        # Continue-as-new to prevent unbounded history
        workflow.continue_as_new(polling_interval_seconds)
# @@@SNIPEND


# @@@SNIPSTART python-pattern-polling-periodic-parent
@workflow.defn
class PeriodicPollingWorkflow:
    @workflow.run
    async def run(self) -> str:
        return await workflow.execute_child_workflow(
            PollingChildWorkflow.run,
            5,
            id="ChildWorkflowPoll",
        )
# @@@SNIPEND
