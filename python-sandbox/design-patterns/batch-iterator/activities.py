from temporalio import activity

from shared import Record

# Stands in for a paginated data source, such as a database table or an API.
RECORDS = [Record(id=f"record-{i}") for i in range(250)]


@activity.defn
async def fetch_page(offset: int, limit: int) -> list[Record]:
    """Returns up to `limit` records, starting at `offset`."""
    return RECORDS[offset : offset + limit]


@activity.defn
async def process_record(record: Record) -> None:
    """Processes one record. Make this idempotent: it can run more than once."""
    activity.logger.info(f"Processing {record.id}")
