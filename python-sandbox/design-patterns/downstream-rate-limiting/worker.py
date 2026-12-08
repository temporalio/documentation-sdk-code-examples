# @@@SNIPSTART python-pattern-downstream-rate-limiting-worker
# This is a dedicated worker for rate-limited activities.
# You will also need a separate worker registered on your workflow task queue.
from temporalio.worker import Worker

from activities import call_api


async def run_worker(client):
    worker = Worker(
        client,
        task_queue="rate-limited-tq",
        activities=[call_api],
        max_task_queue_activities_per_second=5.0,
    )
    await worker.run()
# @@@SNIPEND
