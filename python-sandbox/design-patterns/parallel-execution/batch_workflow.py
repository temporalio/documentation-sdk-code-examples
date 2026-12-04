# @@@SNIPSTART python-pattern-parallel-execution-batch
import asyncio
from datetime import timedelta

from temporalio import workflow

with workflow.unsafe.imports_passed_through():
    from activities import process


@workflow.defn
class BatchWorkflow:
    @workflow.run
    async def run(self, items: list[str], max_parallel: int) -> list[str]:
        results: list[str] = []

        for i in range(0, len(items), max_parallel):
            batch = items[i : i + max_parallel]
            batch_results = await asyncio.gather(
                *[
                    workflow.execute_activity(
                        process,
                        item,
                        start_to_close_timeout=timedelta(seconds=30),
                    )
                    for item in batch
                ]
            )
            results.extend(batch_results)

        return results
# @@@SNIPEND
