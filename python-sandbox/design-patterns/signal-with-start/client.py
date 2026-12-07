# @@@SNIPSTART python-pattern-signal-with-start-client
from temporalio.client import Client

from workflows import AddItemSignal, ShoppingCartWorkflow


async def add_item(
    client: Client, cart_id: str, item_id: str, product_id: str, quantity: int
) -> None:
    # Atomically start workflow (if needed) and deliver signal
    await client.start_workflow(
        ShoppingCartWorkflow.run,
        id=f"cart-{cart_id}",
        task_queue="carts",
        start_signal="add_item",
        start_signal_args=[
            AddItemSignal(item_id=item_id, product_id=product_id, quantity=quantity)
        ],
    )
# @@@SNIPEND
