# @@@SNIPSTART python-pattern-child-workflows-sync
from temporalio import workflow

from child_workflows import ChildWorkflow


@workflow.defn
class ParentWorkflow:
    @workflow.run
    async def run(self, input: str) -> str:
        # Synchronous call - awaits until child completes
        result = await workflow.execute_child_workflow(
            ChildWorkflow.run,
            input,
            id=f"child-{workflow.uuid4()}",
        )

        return f"Parent received: {result}"
# @@@SNIPEND
