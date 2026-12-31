# @@@SNIPSTART python-guide-celery-inspect-activities
import asyncio

from temporalio.client import Client
from temporalio.envconfig import ClientConfig


async def main():
    connect_config = ClientConfig.load_client_connect_config()
    connect_config.setdefault("target_host", "localhost:7233")
    client = await Client.connect(**connect_config)

    query = "TaskQueue = 'email-tasks'"

    # List: like `celery inspect active`, but durable and queryable.
    async for info in client.list_activities(query=query):
        print(f"{info.activity_id} | {info.activity_type} | {info.status.name}")

    # Count: total executions (running, completed, failed), not queued tasks.
    resp = await client.count_activities(query=query)
    print(f"Total activities: {resp.count}")


if __name__ == "__main__":
    asyncio.run(main())
# @@@SNIPEND
