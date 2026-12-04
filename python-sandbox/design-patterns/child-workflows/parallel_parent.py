# @@@SNIPSTART python-pattern-child-workflows-parallel
import asyncio

from temporalio import workflow

from child_workflows import ChildWorkflow


@workflow.defn
class ParallelParentWorkflow:
    @workflow.run
    async def run(self, items: list[str]) -> str:
        # Start all children concurrently using asyncio.gather
        results = await asyncio.gather(
            *[
                workflow.execute_child_workflow(
                    ChildWorkflow.run,
                    item,
                    id=f"child-{workflow.uuid4()}",
                )
                for item in items
            ]
        )

        return ", ".join(results)
# @@@SNIPEND
