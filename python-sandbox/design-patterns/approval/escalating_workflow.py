# @@@SNIPSTART python-pattern-approval-escalation
import asyncio
from datetime import timedelta

from temporalio import workflow

from models import ApprovalData

with workflow.unsafe.imports_passed_through():
    from activities import send_escalation_email


@workflow.defn
class EscalatingApprovalWorkflow:
    def __init__(self) -> None:
        self.approval_data: ApprovalData | None = None
        self.escalated = False

    @workflow.run
    async def run(self, request_id: str, initial_timeout_seconds: int) -> str:
        try:
            # Wait for the first approval within the initial timeout
            await workflow.wait_condition(
                lambda: self.approval_data is not None,
                timeout=timedelta(seconds=initial_timeout_seconds),
            )
        except asyncio.TimeoutError:
            # No response in time: escalate to a manager, then wait longer
            self.escalated = True
            await workflow.execute_activity(
                send_escalation_email,
                start_to_close_timeout=timedelta(seconds=10),
            )

            try:
                # Extended wait for the escalated approval
                await workflow.wait_condition(
                    lambda: self.approval_data is not None,
                    timeout=timedelta(hours=24),
                )
            except asyncio.TimeoutError:
                return "Escalation timeout - auto-rejected"

        decision = self.approval_data.decision
        approver = self.approval_data.approver
        escalation_note = " (escalated)" if self.escalated else ""

        return f"{decision} by {approver}{escalation_note}"

    @workflow.signal
    def submit_approval(self, data: ApprovalData) -> None:
        self.approval_data = data
# @@@SNIPEND
