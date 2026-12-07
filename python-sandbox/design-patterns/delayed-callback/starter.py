# @@@SNIPSTART python-pattern-delayed-callback-starter
import asyncio
import time

from temporalio.client import Client

from shared import TASK_QUEUE, OrderInput, PaymentPayload
from workflows import OrderWorkflow


async def send_webhook(client: Client) -> str:
    order_id = f"order-{int(time.time() * 1000)}"
    order = OrderInput(order_id=order_id, amount=99.99)
    payment = PaymentPayload(payment_id=f"pay-{int(time.time() * 1000)}", amount=99.99)

    print(f"Sending webhook for order {order_id}")

    # Signal-with-Start: atomically starts the workflow (if not running) and
    # delivers the payment signal — this is exactly what your HTTP handler would do.
    handle = await client.start_workflow(
        OrderWorkflow.run,
        order,
        id=f"order-{order_id}",
        task_queue=TASK_QUEUE,
        start_signal="payment_received",
        start_signal_args=[payment],
    )
    print(f"Webhook signal sent: {payment.payment_id}")

    result = await handle.result()
    print(f"Order completed: {result}")
    return result


async def main() -> None:
    client = await Client.connect("localhost:7233")
    await send_webhook(client)


if __name__ == "__main__":
    asyncio.run(main())
# @@@SNIPEND
