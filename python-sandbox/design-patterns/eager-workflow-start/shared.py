from dataclasses import dataclass

TASK_QUEUE = "eager-workflow-start"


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
