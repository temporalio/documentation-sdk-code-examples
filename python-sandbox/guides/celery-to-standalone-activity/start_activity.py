# @@@SNIPSTART python-guide-celery-start-activity
import asyncio
from datetime import timedelta

from temporalio.client import Client

from my_activity import WelcomeEmailInput, send_welcome_email


async def main():
    client = await Client.connect("localhost:7233")

    handle = await client.start_activity(
        send_welcome_email,
        args=[WelcomeEmailInput(42)],
        id="welcome-email-delay",
        task_queue="email-tasks",
        start_to_close_timeout=timedelta(seconds=30),
    )
    print("Activity started")

    # Later, when you actually need the value, await the handle:
    result = await handle.result()
    print(f"Result: {result}")


if __name__ == "__main__":
    asyncio.run(main())
# @@@SNIPEND
