# @@@SNIPSTART python-pattern-worker-specific-taskqueue-workflow
from datetime import timedelta

from temporalio import workflow
from temporalio.exceptions import ActivityError

with workflow.unsafe.imports_passed_through():
    from activities import StoreActivities

MAX_ATTEMPTS = 5


@workflow.defn
class FileProcessingWorkflow:
    @workflow.run
    async def run(self, source: str, destination: str) -> None:
        # Retry the whole sequence, so a failed host is replaced by whichever
        # Worker picks up the next download.
        for attempt in range(1, MAX_ATTEMPTS + 1):
            try:
                await self.process_file(source, destination)
                return
            except ActivityError:
                if attempt == MAX_ATTEMPTS:
                    raise
                workflow.logger.warning(f"Attempt {attempt} failed, retrying on another host")

    async def process_file(self, source: str, destination: str) -> None:
        # @@@SNIPSTART python-pattern-worker-specific-taskqueue-switch
        downloaded = await workflow.execute_activity_method(
            StoreActivities.download,
            source,
            start_to_close_timeout=timedelta(seconds=20),
        )

        processed = await workflow.execute_activity_method(
            StoreActivities.process,
            downloaded.file_name,
            task_queue=downloaded.host_task_queue,
            schedule_to_start_timeout=timedelta(seconds=10),
            start_to_close_timeout=timedelta(seconds=20),
        )
        await workflow.execute_activity_method(
            StoreActivities.upload,
            args=[processed, destination],
            task_queue=downloaded.host_task_queue,
            schedule_to_start_timeout=timedelta(seconds=10),
            start_to_close_timeout=timedelta(seconds=20),
        )
        # @@@SNIPEND python-pattern-worker-specific-taskqueue-switch
# @@@SNIPEND python-pattern-worker-specific-taskqueue-workflow
