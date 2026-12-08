# @@@SNIPSTART python-pattern-activity-dependency-injection-activities
from dataclasses import dataclass

from temporalio import activity

from clients import DBClient, EmailClient


@dataclass
class PaymentActivities:
    db_client: DBClient
    email_client: EmailClient

    @activity.defn
    async def charge_customer(self, order_id: str, amount: int) -> str:
        activity.logger.info(
            "Charging customer", extra={"order_id": order_id, "amount": amount}
        )
        receipt_id = await self.db_client.process_payment(order_id, amount)
        return receipt_id

    @activity.defn
    async def send_receipt(self, email: str, receipt_id: str) -> None:
        await self.email_client.send(email, "Payment Receipt", receipt_id)


# @@@SNIPEND
