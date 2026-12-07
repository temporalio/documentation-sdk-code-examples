# @@@SNIPSTART python-pattern-continue-as-new-suggested
from datetime import timedelta

from temporalio import workflow

with workflow.unsafe.imports_passed_through():
    from activities import fetch_batch, process
    from shared import BATCH_SIZE


@workflow.defn
class DataProcessorWithSuggestionWorkflow:
    @workflow.run
    async def run(self, cursor: str, total_processed: int = 0) -> int:
        while True:
            batch = await workflow.execute_activity(
                fetch_batch,
                args=[cursor, BATCH_SIZE],
                start_to_close_timeout=timedelta(seconds=60),
            )

            for record in batch:
                await workflow.execute_activity(
                    process,
                    record,
                    start_to_close_timeout=timedelta(seconds=60),
                )
                total_processed += 1
                cursor = record.id

                # Check if history is getting large
                if workflow.info().is_continue_as_new_suggested():
                    workflow.continue_as_new(args=[cursor, total_processed])

            if len(batch) < BATCH_SIZE:
                # No more data to process
                return total_processed
# @@@SNIPEND
