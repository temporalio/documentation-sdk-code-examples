# @@@SNIPSTART python-pattern-non-retryable-errors-throw-site
from temporalio import activity
from temporalio.exceptions import ApplicationError

from orders_api import http_client


@activity.defn
async def process_order(order_id: str) -> str:
    response = await http_client.post(f"/orders/{order_id}/process")
    if response.status_code == 404:
        raise ApplicationError(
            f"Order {order_id} not found",
            type="OrderNotFoundError",
            non_retryable=True,
        )
    if response.status_code == 422:
        raise ApplicationError(
            f"Order {order_id} rejected: {response.json().get('detail', 'validation error')}",
            type="ValidationError",
            non_retryable=True,
        )

    response.raise_for_status()
    return response.json()["confirmation_id"]
# @@@SNIPEND
