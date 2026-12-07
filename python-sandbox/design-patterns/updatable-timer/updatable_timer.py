# @@@SNIPSTART python-pattern-updatable-timer-helper
import asyncio
from datetime import timedelta

from temporalio import workflow


class UpdatableTimer:
    def __init__(self, wake_up_time: float) -> None:
        self._wake_up_time = wake_up_time
        self._wake_up_time_updated = False

    async def sleep_until(self, wake_up_time: float) -> None:
        self._wake_up_time = wake_up_time
        while True:
            self._wake_up_time_updated = False
            sleep_secs = self._wake_up_time - workflow.time()
            try:
                await workflow.wait_condition(
                    lambda: self._wake_up_time_updated,
                    timeout=timedelta(seconds=max(sleep_secs, 0)),
                )
                # Condition met: wake-up time was updated, loop to recalculate
            except asyncio.TimeoutError:
                break  # Timer expired

    def update_wake_up_time(self, wake_up_time: float) -> None:
        self._wake_up_time = wake_up_time
        self._wake_up_time_updated = True  # Unblocks wait_condition

    @property
    def wake_up_time(self) -> float:
        return self._wake_up_time
# @@@SNIPEND
