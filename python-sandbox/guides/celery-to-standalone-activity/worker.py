# @@@SNIPSTART python-guide-celery-worker
import asyncio
from concurrent.futures import ThreadPoolExecutor

from temporalio.client import Client
from temporalio.envconfig import ClientConfig
from temporalio.worker import Worker

from my_activity import send_welcome_email


async def main():
    connect_config = ClientConfig.load_client_connect_config()
    connect_config.setdefault("target_host", "localhost:7233")
    client = await Client.connect(**connect_config)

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
