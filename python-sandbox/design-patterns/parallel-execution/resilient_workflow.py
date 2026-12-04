# @@@SNIPSTART python-pattern-parallel-execution-error-handling
import asyncio
from dataclasses import dataclass
from datetime import timedelta

from temporalio import workflow

with workflow.unsafe.imports_passed_through():
    from activities import process


@dataclass
class Result:
    item: str
    output: str | None = None
    error: str | None = None


@workflow.defn
class ResilientParallelWorkflow:
    @workflow.run
    async def run(self, items: list[str]) -> list[Result]:
        tasks = [
            workflow.execute_activity(
                process,
                item,
                start_to_close_timeout=timedelta(seconds=30),
            )
            for item in items
        ]
        outcomes = await asyncio.gather(*tasks, return_exceptions=True)

        results: list[Result] = []
        for item, outcome in zip(items, outcomes):
            if isinstance(outcome, BaseException):
                results.append(Result(item=item, error=str(outcome)))
            else:
                results.append(Result(item=item, output=outcome))
        return results
# @@@SNIPEND
