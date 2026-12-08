# @@@SNIPSTART python-pattern-activity-dependency-injection-worker
import asyncio

from temporalio.client import Client
from temporalio.worker import Worker

from activities import PaymentActivities
from clients import InMemoryDBClient, InMemoryEmailClient
from workflows import PaymentWorkflow


async def main():
    client = await Client.connect("localhost:7233")

    # Inject dependencies at Worker startup
    payment_activities = PaymentActivities(
        db_client=InMemoryDBClient(),
        email_client=InMemoryEmailClient(),
    )

    worker = create_worker(client, payment_activities)
    await worker.run()


def create_worker(client: Client, payment_activities: PaymentActivities) -> Worker:
    return Worker(
        client,
        task_queue="payment",
        workflows=[PaymentWorkflow],
        activities=[
            payment_activities.charge_customer,
            payment_activities.send_receipt,
        ],
    )


if __name__ == "__main__":
    asyncio.run(main())
# @@@SNIPEND
