import asyncio
import json
import urllib.request

from temporalio import activity

from shared import CallbackInput, PaymentPayload


@activity.defn
async def process_payment(payment: PaymentPayload) -> str:
    return f"Payment {payment.payment_id} processed for {payment.amount}"


@activity.defn
async def send_webhook_callback(input: CallbackInput) -> str:
    """POSTs the data to the callback URL. An HTTP error fails the attempt, so
    Temporal retries it."""

    def post() -> int:
        request = urllib.request.Request(
            input.callback_url,
            data=json.dumps({"data": input.data}).encode(),
            headers={"Content-Type": "application/json"},
            method="POST",
        )
        with urllib.request.urlopen(request, timeout=10) as response:
            return response.status

    status = await asyncio.to_thread(post)
    return f"Callback delivered with HTTP {status}"
