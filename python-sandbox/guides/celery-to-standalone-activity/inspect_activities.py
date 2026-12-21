# @@@SNIPSTART python-guide-celery-inspect-activities
import asyncio

from temporalio.client import Client


async def main():
    client = await Client.connect("localhost:7233")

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
