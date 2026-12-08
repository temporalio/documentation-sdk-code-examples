from temporalio import activity


@activity.defn
async def process_record(record_id: str) -> None:
    """Processes one record. Make this idempotent: it can run more than once."""
    activity.logger.info(f"Processing {record_id}")
