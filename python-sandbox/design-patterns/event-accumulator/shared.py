from dataclasses import dataclass


@dataclass
class OrderItem:
    """One event. order_id is the bucket key and item_id the deduplication key."""

    order_id: str
    item_id: str
