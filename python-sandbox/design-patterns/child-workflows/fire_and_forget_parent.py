# @@@SNIPSTART python-pattern-child-workflows-fire-and-forget
from temporalio import workflow
from temporalio.workflow import ParentClosePolicy

from child_workflows import LongRunningChildWorkflow


@workflow.defn
class FireAndForgetParentWorkflow:
    @workflow.run
    async def run(self, data: str) -> None:
        # Start child with ABANDON policy - child survives parent completion
        await workflow.start_child_workflow(
            LongRunningChildWorkflow.run,
            data,
            id=f"child-{workflow.uuid4()}",
            parent_close_policy=ParentClosePolicy.ABANDON,
        )

        # start_child_workflow resolves once the child has started
        # Parent completes, child continues independently
# @@@SNIPEND
