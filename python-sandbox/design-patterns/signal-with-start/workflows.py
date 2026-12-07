# @@@SNIPSTART python-pattern-signal-with-start-workflow
from dataclasses import dataclass

from temporalio import workflow


@dataclass
class AddItemSignal:
    item_id: str
    product_id: str
    quantity: int


@dataclass
class CartItem:
    product_id: str
    quantity: int


@workflow.defn
class ShoppingCartWorkflow:
    def __init__(self) -> None:
        self.processed_items: set[str] = set()
        self.items: list[CartItem] = []

    @workflow.run
    async def run(self) -> None:
        await workflow.wait_condition(lambda: False)  # Run forever (entity workflow)

    @workflow.signal
    def add_item(self, sig: AddItemSignal) -> None:
        if sig.item_id in self.processed_items:
            return  # Idempotency: ignore duplicate signals
        self.processed_items.add(sig.item_id)
        self.items.append(CartItem(product_id=sig.product_id, quantity=sig.quantity))

    # Queries return the cart's contents, because Signals don't return values
    @workflow.query
    def get_items(self) -> list[CartItem]:
        return self.items
# @@@SNIPEND
