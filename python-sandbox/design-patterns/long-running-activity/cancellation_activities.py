# @@@SNIPSTART python-pattern-long-running-activity-cancellation
import asyncio

from temporalio import activity

from work import cleanup_resources, process_line


@activity.defn
async def process_large_file(file_path: str) -> None:
    details = activity.info().heartbeat_details
    current_line = details[0] if details else 0

    try:
        with open(file_path, "r") as f:
            for i, line in enumerate(f):
                if i < current_line:
                    continue

                activity.heartbeat(i)
                # Cancellation is raised at an await, so the loop must await between heartbeats
                await process_line(line)
                current_line = i + 1
    except asyncio.CancelledError:
        cleanup_resources()
        raise
# @@@SNIPEND
