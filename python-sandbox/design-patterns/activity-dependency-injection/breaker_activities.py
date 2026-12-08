# @@@SNIPSTART python-pattern-activity-dependency-injection-breaker-activities
from dataclasses import dataclass

import pybreaker
from temporalio import activity

from clients import EmailClient, PaymentAPI


@dataclass
class PaymentActivities:
    payment_api: PaymentAPI
    email_client: EmailClient
    breaker: pybreaker.CircuitBreaker

    @activity.defn
    async def charge_customer(self, order_id: str, amount: int) -> str:
        activity.logger.info(
            "Charging customer", extra={"order_id": order_id, "amount": amount}
        )
        # Raises pybreaker.CircuitBreakerError when the breaker is open.
        with self.breaker.calling():
            return await self.payment_api.charge(order_id, amount)

    @activity.defn
    async def send_receipt(self, email: str, receipt_id: str) -> None:
        await self.email_client.send(email, "Payment Receipt", receipt_id)


# @@@SNIPEND
