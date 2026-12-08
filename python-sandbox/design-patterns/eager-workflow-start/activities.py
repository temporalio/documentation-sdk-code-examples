import uuid

from temporalio import activity
from temporalio.exceptions import ApplicationError

from shared import Transaction, TransactionRequest


@activity.defn
async def validate_transaction(req: TransactionRequest) -> Transaction:
    if req.amount <= 0:
        raise ApplicationError(f"invalid amount: {req.amount}", non_retryable=True)
    return Transaction(
        id=f"tx-{uuid.uuid4()}", amount=req.amount, currency=req.currency, status="VALIDATED"
    )


@activity.defn
async def settle_transaction(tx: Transaction) -> Transaction:
    return Transaction(id=tx.id, amount=tx.amount, currency=tx.currency, status="SETTLED")
