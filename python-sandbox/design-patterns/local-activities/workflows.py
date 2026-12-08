# @@@SNIPSTART python-pattern-local-activities-workflow
from datetime import timedelta

from temporalio import workflow

with workflow.unsafe.imports_passed_through():
    from activities import reserve_funds, settle_transaction, validate_transaction
    from shared import Transaction, TransactionRequest

LOCAL_ACTIVITY_TIMEOUT = timedelta(seconds=10)


@workflow.defn
class TransactionWorkflow:
    @workflow.run
    async def run(self, req: TransactionRequest) -> Transaction:
        # All three activities run in-process — no server round-trips.
        tx = await workflow.execute_local_activity(
            validate_transaction, req,
            schedule_to_close_timeout=LOCAL_ACTIVITY_TIMEOUT,
        )
        tx = await workflow.execute_local_activity(
            reserve_funds, tx,
            schedule_to_close_timeout=LOCAL_ACTIVITY_TIMEOUT,
        )
        return await workflow.execute_local_activity(
            settle_transaction, tx,
            schedule_to_close_timeout=LOCAL_ACTIVITY_TIMEOUT,
        )
# @@@SNIPEND
