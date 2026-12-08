from dataclasses import dataclass

DEFAULT_TASK_QUEUE = "FileProcessing"


# @@@SNIPSTART python-pattern-worker-specific-taskqueue-result
@dataclass
class TaskQueueFileNamePair:
    host_task_queue: str
    file_name: str
# @@@SNIPEND
