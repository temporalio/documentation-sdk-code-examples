from dataclasses import dataclass

TASK_QUEUE = "batch-iterator"
# Records per Workflow run. Each record adds history events, so the page size
# bounds the history of every run.
PAGE_SIZE = 100


@dataclass
class Record:
    id: str
