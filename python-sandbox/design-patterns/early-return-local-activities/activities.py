import asyncio
import uuid

from temporalio import activity
from temporalio.exceptions import ApplicationError

from shared import Transaction, TransactionRequest

# Seconds the settlement step takes, so callers can see the early return.
COMPLETION_SECONDS = 2.0


@activity.defn
async def validate_transaction(req: TransactionRequest) -> Transaction:
    if req.amount <= 0:
        raise ApplicationError(
            f"invalid amount: {req.amount}", type="InvalidAmount", non_retryable=True
        )
    return Transaction(
        id=f"tx-{uuid.uuid4()}", amount=req.amount, currency=req.currency, status="VALIDATED"
    )


@activity.defn
async def init_transaction(tx: Transaction) -> Transaction:
    """Opens the transaction in the ledger for its currency."""
    if tx.currency not in ("USD", "EUR"):
        raise ApplicationError(
            f"no ledger for currency {tx.currency}", type="UnsupportedCurrency", non_retryable=True
        )
    return Transaction(id=tx.id, amount=tx.amount, currency=tx.currency, status="INITIALIZED")


@activity.defn
async def complete_transaction(tx: Transaction) -> None:
    """Settles the transaction with slow external systems."""
    await asyncio.sleep(COMPLETION_SECONDS)


@activity.defn
async def cancel_transaction(tx: Transaction) -> None:
    """Releases anything Phase 1 set up for the transaction."""
