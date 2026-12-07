"""Stand-ins for the account and payment services. Accounts whose number starts
with "invalid" don't exist."""

import uuid


class AccountService:
    async def exists(self, account: str) -> bool:
        return not account.startswith("invalid")


class PaymentService:
    def __init__(self) -> None:
        self.transfers: list[tuple[str, str, float]] = []

    async def transfer(self, from_account: str, to_account: str, amount: float) -> str:
        self.transfers.append((from_account, to_account, amount))
        return f"tx-{uuid.uuid4()}"


account_service = AccountService()
payment_service = PaymentService()
