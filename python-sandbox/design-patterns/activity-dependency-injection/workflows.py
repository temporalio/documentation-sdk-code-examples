# @@@SNIPSTART python-pattern-activity-dependency-injection-workflow
from datetime import timedelta

from temporalio import workflow

with workflow.unsafe.imports_passed_through():
    from activities import PaymentActivities


@workflow.defn
class PaymentWorkflow:
    @workflow.run
    async def run(self, order_id: str, amount: int, email: str) -> None:
        receipt_id = await workflow.execute_activity_method(
            PaymentActivities.charge_customer,
            args=[order_id, amount],
            start_to_close_timeout=timedelta(seconds=30),
        )

        await workflow.execute_activity_method(
            PaymentActivities.send_receipt,
            args=[email, receipt_id],
            start_to_close_timeout=timedelta(seconds=30),
        )


# @@@SNIPEND
