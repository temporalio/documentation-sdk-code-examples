from dataclasses import dataclass
from datetime import timedelta

from temporalio import workflow

# ApprovalWorkflow approves orders up to this amount.
APPROVAL_LIMIT = 1000


@dataclass
class Order:
    id: str
    requires_approval: bool
    amount: float


@workflow.defn
class ChildWorkflow:
    @workflow.run
    async def run(self, input: str) -> str:
        return f"processed {input}"


@workflow.defn
class LongRunningChildWorkflow:
    """Keeps running after its parent completes."""

    @workflow.run
    async def run(self, data: str) -> str:
        await workflow.sleep(timedelta(hours=1))
        return f"finished {data}"


@workflow.defn
class ApprovalWorkflow:
    @workflow.run
    async def run(self, order: Order) -> bool:
        return order.amount <= APPROVAL_LIMIT


@workflow.defn
class FulfillmentWorkflow:
    @workflow.run
    async def run(self, order: Order) -> str:
        return f"Order {order.id} fulfilled"
