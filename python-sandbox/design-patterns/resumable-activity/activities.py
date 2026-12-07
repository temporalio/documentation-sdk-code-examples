# @@@SNIPSTART python-pattern-resumable-activity-activity
from temporalio import activity
from temporalio.exceptions import ApplicationError

from services import account_service, payment_service
from shared import TransferInput


@activity.defn
async def execute_transfer(transfer: TransferInput) -> str:
    # Non-retryable: bad account number requires a human correction, not a retry.
    if not await account_service.exists(transfer.to_account):
        raise ApplicationError(
            f"Account {transfer.to_account} not found",
            type="AccountNotFoundError",
            non_retryable=True,
        )
    # Other exceptions propagate as retryable so the RetryPolicy handles them.
    return await payment_service.transfer(
        transfer.from_account, transfer.to_account, transfer.amount
    )
# @@@SNIPEND
