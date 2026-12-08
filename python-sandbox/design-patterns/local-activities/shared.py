from dataclasses import dataclass

TASK_QUEUE = "local-activities"


@dataclass
class TransactionRequest:
    id: str
    amount: int


@dataclass
class Transaction:
    id: str
    amount: int
    status: str
