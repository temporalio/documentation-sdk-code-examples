import asyncio
import uuid

from temporalio import activity
from temporalio.exceptions import ApplicationError

from shared import Transaction, TransactionRequest

# Seconds the completion step takes, so callers can see the early return.
COMPLETION_SECONDS = 2.0


@activity.defn
async def init_transaction(request: TransactionRequest) -> Transaction:
    """Validates the request and reserves a transaction ID."""
    if request.amount <= 0:
        raise ApplicationError(
            f"invalid amount: {request.amount}", type="InvalidAmount", non_retryable=True
        )
    return Transaction(id=f"tx-{uuid.uuid4()}", status="INITIALIZED")


@activity.defn
async def complete_transaction(tx: Transaction) -> None:
    await asyncio.sleep(COMPLETION_SECONDS)


@activity.defn
async def cancel_transaction(tx: Transaction | None) -> None:
    pass
