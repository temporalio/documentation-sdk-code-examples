from temporalio import activity
from temporalio.exceptions import ApplicationError

from shared import Transaction, TransactionRequest


@activity.defn
async def validate_transaction(req: TransactionRequest) -> Transaction:
    if req.amount <= 0:
        raise ApplicationError("Amount must be positive", non_retryable=True)
    return Transaction(id=req.id, amount=req.amount, status="validated")


@activity.defn
async def reserve_funds(tx: Transaction) -> Transaction:
    return Transaction(id=tx.id, amount=tx.amount, status="reserved")


@activity.defn
async def settle_transaction(tx: Transaction) -> Transaction:
    return Transaction(id=tx.id, amount=tx.amount, status="settled")
