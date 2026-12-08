from dataclasses import dataclass

TASK_QUEUE = "early-return-local-activities"


@dataclass
class TransactionRequest:
    amount: float
    currency: str


@dataclass
class Transaction:
    id: str
    amount: float
    currency: str
    status: str
