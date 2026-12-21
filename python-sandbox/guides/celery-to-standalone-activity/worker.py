# @@@SNIPSTART python-guide-celery-worker
import asyncio
from concurrent.futures import ThreadPoolExecutor

from temporalio.client import Client
from temporalio.worker import Worker

from my_activity import send_welcome_email


async def main():
    client = await Client.connect("localhost:7233")

    worker = Worker(
        client,
        task_queue="email-tasks",
        activities=[send_welcome_email],
        activity_executor=ThreadPoolExecutor(max_workers=5),
    )
    print("Worker running...")
    await worker.run()


if __name__ == "__main__":
    asyncio.run(main())
# @@@SNIPEND
