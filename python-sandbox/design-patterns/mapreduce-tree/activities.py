from temporalio import activity


@activity.defn
async def process_leaf(record: str) -> str:
    """Processes one record and returns its result."""
    return f"processed-{record}"
