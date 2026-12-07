from dataclasses import dataclass


@dataclass
class TransactionRequest:
    amount: float
    currency: str


@dataclass
class Transaction:
    id: str
    status: str
