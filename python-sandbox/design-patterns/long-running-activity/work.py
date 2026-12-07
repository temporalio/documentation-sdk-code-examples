"""Stand-ins for the work the long-running Activities do. Tests replace them to
record what was processed, make items fail, or request cancellation."""

import asyncio


async def process_line(line: str) -> None:
    await asyncio.sleep(0)  # Stands in for I/O


async def process_item(item_id: str) -> None:
    pass


def cleanup_resources() -> None:
    pass
