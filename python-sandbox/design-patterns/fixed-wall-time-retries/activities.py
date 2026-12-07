from temporalio import activity


@activity.defn
async def authorize_transaction(transaction_id: str) -> str:
    """Asks the payment processor to authorize the transaction."""
    return f"Authorized {transaction_id}"
