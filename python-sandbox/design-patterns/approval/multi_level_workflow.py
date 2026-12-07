# @@@SNIPSTART python-pattern-approval-multi-level-workflow
import asyncio
from datetime import timedelta

from temporalio import workflow

from models import MultiLevelApprovalData


@workflow.defn
class MultiLevelApprovalWorkflow:
    def __init__(self) -> None:
        self.approvals: list[MultiLevelApprovalData] = []

    @workflow.run
    async def run(self, request_id: str, timeout_per_level_seconds: int) -> str:
        required_levels = ["L1", "L2", "L3"]
        timeout = timedelta(seconds=timeout_per_level_seconds)

        # Require approval at each level in sequence
        for level in required_levels:
            try:
                # Wait for a Signal carrying this level's approval
                await workflow.wait_condition(
                    lambda lv=level: any(a.level == lv for a in self.approvals),
                    timeout=timeout,
                )
            except asyncio.TimeoutError:
                return f"Timeout at {level}"

            approval = next(a for a in self.approvals if a.level == level)
            # Stop the chain early if any level rejects
            if approval.decision == "REJECTED":
                return f"Rejected at {level} by {approval.approver}"

        return "Fully approved through all levels"

    # Signal handler: collect each level's approval as it arrives
    @workflow.signal
    def submit_approval(self, data: MultiLevelApprovalData) -> None:
        self.approvals.append(data)
# @@@SNIPEND
