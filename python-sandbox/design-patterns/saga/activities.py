from temporalio import activity
from temporalio.exceptions import ApplicationError

from shared import OpenAccountRequest

# Forward steps. Each one would call a separate service in a real application.


@activity.defn
async def create_account(req: OpenAccountRequest) -> None:
    activity.logger.info(f"Created account {req.account_id}")


@activity.defn
async def add_address(req: OpenAccountRequest) -> None:
    activity.logger.info(f'Added address "{req.address}" to account {req.account_id}')


@activity.defn
async def add_client(req: OpenAccountRequest) -> None:
    activity.logger.info(f"Added client {req.client_email} to account {req.account_id}")


@activity.defn
async def add_bank_account(req: OpenAccountRequest) -> None:
    # Fail on purpose so the Workflow runs its compensations.
    # Non-retryable, so the failure reaches the Workflow without retry delays.
    raise ApplicationError(
        f"Bank rejected account {req.bank_account_id}",
        type="BankAccountRejected",
        non_retryable=True,
    )


# Compensations. Each one is idempotent and safe to run when its forward step
# never ran, because the Workflow registers it before running that step.


@activity.defn
async def clear_postal_addresses(req: OpenAccountRequest) -> None:
    activity.logger.info(f"Compensation: cleared postal addresses for account {req.account_id}")


@activity.defn
async def remove_client(req: OpenAccountRequest) -> None:
    activity.logger.info(
        f"Compensation: removed client {req.client_email} from account {req.account_id}"
    )


@activity.defn
async def disconnect_bank_accounts(req: OpenAccountRequest) -> None:
    activity.logger.info(
        f"Compensation: disconnected bank accounts from account {req.account_id}"
    )
