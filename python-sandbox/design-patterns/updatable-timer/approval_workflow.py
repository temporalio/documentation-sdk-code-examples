# @@@SNIPSTART python-pattern-updatable-timer-approval
import asyncio
from datetime import timedelta

from temporalio import workflow


@workflow.defn
class ApprovalWorkflow:
    def __init__(self) -> None:
        self._approved = False
        self._status = "PENDING"

    @workflow.run
    async def run(self, approval_deadline: float) -> str:
        timeout_secs = approval_deadline - workflow.time()
        try:
            await workflow.wait_condition(
                lambda: self._approved,
                timeout=timedelta(seconds=max(timeout_secs, 0)),
            )
            self._status = "APPROVED"
        except asyncio.TimeoutError:
            self._status = "REJECTED"
        return self._status

    @workflow.signal
    def approve(self) -> None:
        self._approved = True

    @workflow.query
    def get_status(self) -> str:
        return self._status
# @@@SNIPEND
