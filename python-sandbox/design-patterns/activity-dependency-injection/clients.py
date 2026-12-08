"""Dependency interfaces and in-memory implementations for the examples."""

import asyncio
from dataclasses import dataclass, field
from typing import Protocol


class DBClient(Protocol):
    async def process_payment(self, order_id: str, amount: int) -> str: ...


class EmailClient(Protocol):
    async def send(self, to: str, subject: str, body: str) -> None: ...


class PaymentAPI(Protocol):
    async def charge(self, order_id: str, amount: int) -> str: ...


@dataclass
class InMemoryDBClient:
    """Keeps payments in memory instead of a database."""

    payments: list[tuple[str, int]] = field(default_factory=list)

    async def process_payment(self, order_id: str, amount: int) -> str:
        self.payments.append((order_id, amount))
        return f"receipt-{order_id}"


@dataclass
class InMemoryEmailClient:
    """Records messages instead of sending them."""

    sent: list[tuple[str, str, str]] = field(default_factory=list)

    async def send(self, to: str, subject: str, body: str) -> None:
        self.sent.append((to, subject, body))


class PaymentAPIUnavailableError(Exception):
    pass


@dataclass
class FakePaymentAPI:
    """Counts its calls and fails every call while `down` is set."""

    down: bool = False
    calls: int = 0

    async def charge(self, order_id: str, amount: int) -> str:
        self.calls += 1
        await asyncio.sleep(0)
        if self.down:
            raise PaymentAPIUnavailableError("payment API unavailable")
        return f"charge-{order_id}"
