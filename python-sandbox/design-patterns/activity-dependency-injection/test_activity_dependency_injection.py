import uuid

import pybreaker
import pytest
from temporalio.testing import ActivityEnvironment, WorkflowEnvironment

import breaker_activities
from activities import PaymentActivities
from breaker_worker import new_breaker
from clients import (
    FakePaymentAPI,
    InMemoryDBClient,
    InMemoryEmailClient,
    PaymentAPIUnavailableError,
)
from worker import create_worker
from workflows import PaymentWorkflow

ATTEMPTS = 10


async def test_activities_use_injected_dependencies():
    # The Activities run against in-memory dependencies, with no database or
    # mail server.
    db = InMemoryDBClient()
    email = InMemoryEmailClient()
    activities = PaymentActivities(db_client=db, email_client=email)
    env = ActivityEnvironment()

    receipt_id = await env.run(activities.charge_customer, "order-1", 4200)
    await env.run(activities.send_receipt, "customer@example.com", receipt_id)

    assert receipt_id == "receipt-order-1"
    assert db.payments == [("order-1", 4200)]
    assert email.sent == [
        ("customer@example.com", "Payment Receipt", "receipt-order-1")
    ]


async def test_worker_shares_injected_dependencies():
    # Every Workflow on the Worker uses the one set of dependencies injected at
    # startup.
    db = InMemoryDBClient()
    email = InMemoryEmailClient()
    async with await WorkflowEnvironment.start_local() as env:
        worker = create_worker(
            env.client, PaymentActivities(db_client=db, email_client=email)
        )
        async with worker:
            for i in range(1, 4):
                await env.client.execute_workflow(
                    PaymentWorkflow.run,
                    args=[f"order-{i}", i * 100, f"customer{i}@example.com"],
                    id=f"payment-{uuid.uuid4()}",
                    task_queue="payment",
                )

    assert sorted(db.payments) == [("order-1", 100), ("order-2", 200), ("order-3", 300)]
    assert sorted(email.sent) == [
        (f"customer{i}@example.com", "Payment Receipt", f"receipt-order-{i}")
        for i in range(1, 4)
    ]


async def charge_while_down(api: FakePaymentAPI, breaker_for) -> list[BaseException]:
    errors = []
    for _ in range(ATTEMPTS):
        activities = breaker_activities.PaymentActivities(
            payment_api=api, email_client=InMemoryEmailClient(), breaker=breaker_for()
        )
        with pytest.raises(Exception) as err:
            await ActivityEnvironment().run(activities.charge_customer, "order-1", 100)
        errors.append(err.value)
    return errors


async def test_shared_breaker_opens():
    # One breaker shared by every execution opens on the fifth failure, then
    # fails calls without reaching the API.
    api = FakePaymentAPI(down=True)
    breaker = new_breaker()

    errors = await charge_while_down(api, lambda: breaker)

    assert api.calls == 5
    assert breaker.current_state == pybreaker.STATE_OPEN
    assert all(isinstance(e, PaymentAPIUnavailableError) for e in errors[:4])
    # pybreaker raises CircuitBreakerError for the failure that opens it too.
    assert all(isinstance(e, pybreaker.CircuitBreakerError) for e in errors[4:])


async def test_breaker_per_execution_never_opens():
    # A new breaker per execution starts with empty counters every time, so it
    # never opens and every call reaches the API.
    api = FakePaymentAPI(down=True)

    errors = await charge_while_down(api, new_breaker)

    assert api.calls == ATTEMPTS
    assert all(isinstance(e, PaymentAPIUnavailableError) for e in errors)


async def test_breaker_passes_result_through():
    activities = breaker_activities.PaymentActivities(
        payment_api=FakePaymentAPI(),
        email_client=InMemoryEmailClient(),
        breaker=new_breaker(),
    )
    assert (
        await ActivityEnvironment().run(activities.charge_customer, "order-1", 100)
        == "charge-order-1"
    )
