from temporalio import activity

from shared import OrderItem


@activity.defn
async def process_items(bucket_key: str, items: list[OrderItem]) -> str:
    """Processes one accumulated batch."""
    return f"Order {bucket_key}: {len(items)} items fulfilled"
