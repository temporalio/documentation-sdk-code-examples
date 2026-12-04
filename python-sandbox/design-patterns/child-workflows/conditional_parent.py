# @@@SNIPSTART python-pattern-child-workflows-conditional
from temporalio import workflow

from child_workflows import ApprovalWorkflow, FulfillmentWorkflow, Order


@workflow.defn
class ConditionalParentWorkflow:
    @workflow.run
    async def run(self, order: Order) -> str:
        if order.requires_approval:
            approved = await workflow.execute_child_workflow(
                ApprovalWorkflow.run,
                order,
                id=f"approval-{order.id}",
            )

            if not approved:
                return "Order rejected"

        return await workflow.execute_child_workflow(
            FulfillmentWorkflow.run,
            order,
            id=f"fulfillment-{order.id}",
        )
# @@@SNIPEND
