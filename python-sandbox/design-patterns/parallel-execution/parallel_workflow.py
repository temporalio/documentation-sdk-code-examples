# @@@SNIPSTART python-pattern-parallel-execution-basic
import asyncio
from datetime import timedelta

from temporalio import workflow

with workflow.unsafe.imports_passed_through():
    from activities import process


@workflow.defn
class ParallelWorkflow:
    @workflow.run
    async def run(self, items: list[str]) -> list[str]:
        results = await asyncio.gather(
            *[
                workflow.execute_activity(
                    process,
                    item,
                    start_to_close_timeout=timedelta(seconds=30),
                )
                for item in items
            ]
        )
        return list(results)
# @@@SNIPEND
