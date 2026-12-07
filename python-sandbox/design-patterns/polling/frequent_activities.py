# @@@SNIPSTART python-pattern-polling-frequent-activity
import asyncio

from temporalio import activity

from service import external_service


@activity.defn
async def do_poll() -> str:
    while True:
        activity.heartbeat()

        result = await external_service.check_status()

        if result == "COMPLETED":
            return result

        await asyncio.sleep(1)
# @@@SNIPEND
