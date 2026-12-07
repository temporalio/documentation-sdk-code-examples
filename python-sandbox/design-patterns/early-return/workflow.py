# @@@SNIPSTART python-pattern-early-return-workflow
from datetime import timedelta

from temporalio import workflow

with workflow.unsafe.imports_passed_through():
    from activities import cancel_transaction, complete_transaction, init_transaction
    from shared import Transaction, TransactionRequest


@workflow.defn
class TransactionWorkflow:
    def __init__(self) -> None:
        self.tx: Transaction | None = None
        self.init_done = False
        self.init_err: Exception | None = None

    @workflow.run
    async def run(self, tx_request: TransactionRequest) -> Transaction | None:
        # Phase 1: Fast synchronous initialization (local activity)
        try:
            self.tx = await workflow.execute_local_activity(
                init_transaction,
                tx_request,
                schedule_to_close_timeout=timedelta(seconds=5),
            )
        except Exception as e:
            self.init_err = e
        finally:
            self.init_done = True  # Signal update handler

        # Phase 2: Slow asynchronous completion
        if self.init_err is not None:
            await workflow.execute_activity(
                cancel_transaction,
                self.tx,
                start_to_close_timeout=timedelta(seconds=30),
            )
            return None

        await workflow.execute_activity(
            complete_transaction,
            self.tx,
            start_to_close_timeout=timedelta(seconds=30),
        )
        return self.tx

    @workflow.update
    async def return_init_result(self) -> Transaction:
        await workflow.wait_condition(lambda: self.init_done)
        if self.init_err is not None:
            raise self.init_err
        return self.tx
# @@@SNIPEND
