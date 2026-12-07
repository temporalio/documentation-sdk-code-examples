from dataclasses import dataclass

# The most records one fetch_batch call returns.
BATCH_SIZE = 100


@dataclass
class Record:
    """One item from the data source."""

    id: str
