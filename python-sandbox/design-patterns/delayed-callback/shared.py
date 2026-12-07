from dataclasses import dataclass

TASK_QUEUE = "delayed-callback"


@dataclass
class OrderInput:
    order_id: str
    amount: float


@dataclass
class PaymentPayload:
    """The body of the inbound payment webhook."""

    payment_id: str
    amount: float


@dataclass
class CallbackInput:
    callback_url: str
    data: str
    delay_seconds: int


@dataclass
class JobInput:
    payload: str


@dataclass
class JobResult:
    result: str
