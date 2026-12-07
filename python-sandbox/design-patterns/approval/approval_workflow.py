# @@@SNIPSTART python-pattern-approval-workflow
import asyncio
from datetime import timedelta

from temporalio import workflow

from models import ApprovalData


@workflow.defn
class ApprovalWorkflow:
    def __init__(self) -> None:
        self.approval_data: ApprovalData | None = None
        self.status = "PENDING"

    @workflow.run
    async def run(self, request_id: str, timeout_seconds: int) -> str:
        try:
            # Block until the Signal sets approval_data, or raise on timeout
            await workflow.wait_condition(
                lambda: self.approval_data is not None,
                timeout=timedelta(seconds=timeout_seconds),
            )
            self.status = self.approval_data.decision
            return f"Request {request_id} {self.status} by {self.approval_data.approver}"
        except asyncio.TimeoutError:
            self.status = "TIMEOUT"
            return f"Request {request_id} timed out"

    # Signal handler: an external approver submits the decision
    @workflow.signal
    def submit_approval(self, data: ApprovalData) -> None:
        self.approval_data = data

    # Query handler: read current status without mutating state
    @workflow.query
    def get_status(self) -> str:
        return self.status
# @@@SNIPEND
