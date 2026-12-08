from datetime import timedelta

from temporalio import workflow

with workflow.unsafe.imports_passed_through():
    from activities import settle_transaction, validate_transaction
    from shared import Transaction, TransactionRequest


@workflow.defn
class TransactionWorkflow:
    @workflow.run
    async def run(self, req: TransactionRequest) -> Transaction:
        # Local Activities keep the whole Workflow in one Workflow Task.
        tx = await workflow.execute_local_activity(
            validate_transaction, req, schedule_to_close_timeout=timedelta(seconds=5)
        )
        return await workflow.execute_local_activity(
            settle_transaction, tx, schedule_to_close_timeout=timedelta(seconds=5)
        )
