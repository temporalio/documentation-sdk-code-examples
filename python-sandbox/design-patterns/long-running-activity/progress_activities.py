# @@@SNIPSTART python-pattern-long-running-activity-progress
from temporalio import activity

from work import process_line


@activity.defn
async def process_large_file(file_path: str) -> None:
    details = activity.info().heartbeat_details
    start_line = details[0] if details else 0

    with open(file_path, "r") as f:
        for i, line in enumerate(f):
            if i < start_line:
                continue

            await process_line(line)

            if (i + 1) % 100 == 0:
                activity.heartbeat(i + 1)
# @@@SNIPEND
