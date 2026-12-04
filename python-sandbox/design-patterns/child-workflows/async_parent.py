# @@@SNIPSTART python-pattern-child-workflows-async
from temporalio import workflow
from temporalio.workflow import ParentClosePolicy

from child_workflows import ChildWorkflow


@workflow.defn
class AsyncParentWorkflow:
    @workflow.run
    async def run(self, input: str) -> str:
        handle = await workflow.start_child_workflow(
            ChildWorkflow.run,
            input,
            id=f"child-{workflow.uuid4()}",
            parent_close_policy=ParentClosePolicy.ABANDON,
        )

        return handle.id
# @@@SNIPEND
