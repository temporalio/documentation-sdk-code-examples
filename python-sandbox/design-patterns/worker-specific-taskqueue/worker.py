# @@@SNIPSTART python-pattern-worker-specific-taskqueue-worker
import asyncio
import socket
import uuid

from temporalio.client import Client
from temporalio.worker import Worker

from activities import StoreActivities
from shared import DEFAULT_TASK_QUEUE
from workflows import FileProcessingWorkflow


def create_workers(client: Client, activities: StoreActivities) -> tuple[Worker, Worker]:
    store_activities = [activities.download, activities.process, activities.upload]
    default_worker = Worker(
        client,
        task_queue=DEFAULT_TASK_QUEUE,
        workflows=[FileProcessingWorkflow],
        activities=store_activities,
    )
    host_worker = Worker(
        client,
        task_queue=activities.host_task_queue,
        activities=store_activities,
    )
    return default_worker, host_worker


async def main():
    client = await Client.connect("localhost:7233")

    host_task_queue = f"FileProcessing-{socket.gethostname()}-{uuid.uuid4()}"
    default_worker, host_worker = create_workers(client, StoreActivities(host_task_queue))

    await asyncio.gather(default_worker.run(), host_worker.run())


if __name__ == "__main__":
    asyncio.run(main())
# @@@SNIPEND
