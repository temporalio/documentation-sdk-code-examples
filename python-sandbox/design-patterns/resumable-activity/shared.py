from dataclasses import dataclass


@dataclass
class TransferInput:
    from_account: str
    to_account: str
    amount: float
