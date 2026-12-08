# @@@SNIPSTART python-pattern-worker-specific-taskqueue-activities
import os
import shutil
import tempfile
import uuid

from temporalio import activity
from temporalio.exceptions import ApplicationError

from shared import TaskQueueFileNamePair


class StoreActivities:
    """The host-specific Task Queue name is injected at Worker startup."""

    def __init__(self, host_task_queue: str) -> None:
        self.host_task_queue = host_task_queue
        # Stands in for this host's local disk.
        self.local_dir = tempfile.mkdtemp(prefix="file-processing-")

    @activity.defn
    async def download(self, source: str) -> TaskQueueFileNamePair:
        # A unique name, so concurrent Workflows don't overwrite each other's files.
        local_file = os.path.join(self.local_dir, f"{uuid.uuid4()}-{os.path.basename(source)}")
        shutil.copyfile(source, local_file)
        return TaskQueueFileNamePair(
            host_task_queue=self.host_task_queue,
            file_name=local_file,
        )

    @activity.defn
    async def process(self, file_name: str) -> str:
        self._require_local(file_name)
        processed = file_name + ".processed"
        with open(file_name) as src, open(processed, "w") as dst:
            dst.write(src.read().upper())
        return processed

    @activity.defn
    async def upload(self, file_name: str, destination: str) -> None:
        self._require_local(file_name)
        shutil.copyfile(file_name, destination)

    def _require_local(self, file_name: str) -> None:
        if os.path.dirname(file_name) != self.local_dir:
            raise ApplicationError(
                f"{file_name} is not on this host", type="FileNotOnHost", non_retryable=True
            )
# @@@SNIPEND
