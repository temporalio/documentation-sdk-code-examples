# @@@SNIPSTART python-pattern-updatable-timer-multi-extension
from temporalio import workflow

from updatable_timer import UpdatableTimer


@workflow.defn
class MultiExtensionApprovalWorkflow:
    def __init__(self) -> None:
        self._timer = UpdatableTimer(0)
        self._approved = False
        self._rejected = False

    @workflow.run
    async def run(self, initial_deadline: float) -> str:
        await self._timer.sleep_until(initial_deadline)

        if not self._approved:
            self._rejected = True
        return "REJECTED" if self._rejected else "APPROVED"

    @workflow.signal
    def extend_deadline(self, new_deadline: float) -> None:
        if not self._approved and not self._rejected:
            self._timer.update_wake_up_time(new_deadline)

    @workflow.signal
    def approve(self) -> None:
        self._approved = True
# @@@SNIPEND
