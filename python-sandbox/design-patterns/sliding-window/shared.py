from dataclasses import dataclass, field

TASK_QUEUE = "sliding-window"
COMPLETION_SIGNAL = "recordCompleted"
# Concurrent child Workflows. Each in-flight child counts toward the parent's
# 2,000 pending-actions limit.
WINDOW_SIZE = 50


@dataclass
class SlidingWindowInput:
    record_ids: list[str]
    window_size: int = WINDOW_SIZE
    # The next record to start a child for.
    start_index: int = 0
    # Records completed across all runs.
    total_processed: int = 0
    # Children started by earlier runs that haven't signaled yet.
    active: int = 0
