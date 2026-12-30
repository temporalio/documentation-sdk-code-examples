# @@@SNIPSTART python-schedules-refresh-time-zone
import asyncio

from temporalio.client import Client, ScheduleUpdate, ScheduleUpdateInput


async def main():
    client = await Client.connect("localhost:7233")
    handle = client.get_schedule_handle("workflow-schedule-id")

    async def keep_schedule(input: ScheduleUpdateInput) -> ScheduleUpdate:
        # Return the Schedule unchanged to apply the current time zone rules.
        return ScheduleUpdate(schedule=input.description.schedule)

    await handle.update(keep_schedule)


if __name__ == "__main__":
    asyncio.run(main())
# @@@SNIPEND
