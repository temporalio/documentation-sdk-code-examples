# @@@SNIPSTART python-pattern-activity-dependency-injection-breaker-worker
import asyncio

import pybreaker
from temporalio.client import Client
from temporalio.worker import Worker

from breaker_activities import PaymentActivities
from clients import FakePaymentAPI, InMemoryEmailClient
from workflows import PaymentWorkflow


async def main():
    client = await Client.connect("localhost:7233")

    # Construct the breaker once at Worker startup so its failure
    # counters are shared across all Activity executions.
    payment_activities = PaymentActivities(
        payment_api=FakePaymentAPI(),
        email_client=InMemoryEmailClient(),
        breaker=new_breaker(),
    )

    worker = Worker(
        client,
        task_queue="payment",
        workflows=[PaymentWorkflow],
        activities=[
            payment_activities.charge_customer,
            payment_activities.send_receipt,
        ],
    )
    await worker.run()


def new_breaker() -> pybreaker.CircuitBreaker:
    return pybreaker.CircuitBreaker(fail_max=5, reset_timeout=30)


if __name__ == "__main__":
    asyncio.run(main())
# @@@SNIPEND
