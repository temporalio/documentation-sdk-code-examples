from temporalio import activity

from shared import Record

# The size of the sample data source.
TOTAL_RECORDS = 250


def _record_id(n: int) -> str:
    """IDs sort in record order."""
    return f"record-{n:04d}"


@activity.defn
async def fetch_batch(cursor: str, size: int) -> list[Record]:
    """Returns up to size records that come after cursor. An empty cursor starts from the beginning."""
    batch: list[Record] = []
    for n in range(1, TOTAL_RECORDS + 1):
        if len(batch) == size:
            break
        record_id = _record_id(n)
        if record_id > cursor:
            batch.append(Record(id=record_id))
    return batch


@activity.defn
async def process(record: Record) -> None:
    """Handles one record."""
