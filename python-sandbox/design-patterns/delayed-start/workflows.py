from temporalio import workflow


@workflow.defn
class DelayedStartWorkflow:
    """The Workflow the first example starts with a delay."""

    @workflow.run
    async def run(self) -> str:
        return "started"


# @@@SNIPSTART python-pattern-delayed-start-notification-workflow
@workflow.defn
class NotificationWorkflow:
    @workflow.run
    async def run(self, message: str) -> None:
        workflow.logger.info(f"Sending notification: {message}")
# @@@SNIPEND


# @@@SNIPSTART python-pattern-delayed-start-cancellable
@workflow.defn
class DelayedOrderWorkflow:
    def __init__(self) -> None:
        self._cancelled = False
        self._status = "SCHEDULED"

    @workflow.run
    async def run(self, order_id: str) -> None:
        if self._cancelled:
            self._status = "CANCELLED"
            return

        self._status = "PROCESSING"
        # Process order logic
        self._status = "COMPLETED"

    @workflow.signal
    async def cancel(self) -> None:
        self._cancelled = True

    @workflow.query
    def get_status(self) -> str:
        return self._status
# @@@SNIPEND
