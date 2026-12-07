from temporalio import activity


@activity.defn
async def process_record(index: int) -> None:
    """Processes one record, fetched by its position in the record set."""
