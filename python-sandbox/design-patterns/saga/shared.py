from dataclasses import dataclass

TASK_QUEUE = "design-patterns-saga"


@dataclass
class OpenAccountRequest:
    account_id: str
    address: str
    client_email: str
    bank_account_id: str
