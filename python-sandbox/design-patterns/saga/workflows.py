import asyncio
from datetime import timedelta

from temporalio import workflow
from temporalio.exceptions import ActivityError

with workflow.unsafe.imports_passed_through():
    from activities import (
        add_address,
        add_bank_account,
        add_client,
        clear_postal_addresses,
        create_account,
        disconnect_bank_accounts,
        remove_client,
    )
    from shared import OpenAccountRequest


# @@@SNIPSTART python-pattern-saga-pattern-workflow
@workflow.defn
class OpenAccountWorkflow:
    @workflow.run
    async def run(self, req: OpenAccountRequest) -> str:
        # Compensation Activities, in the order they were registered.
        compensations = []

        try:
            # Step 1: create_account has no compensation. Leaving an empty
            # account stub on later failure is acceptable.
            await self.run_step(create_account, req)

            # Register compensation for Step 2 BEFORE execution
            compensations.append(clear_postal_addresses)
            await self.run_step(add_address, req)

            # Register compensation for Step 3 BEFORE execution
            compensations.append(remove_client)
            await self.run_step(add_client, req)

            # Register compensation for Step 4 BEFORE execution
            compensations.append(disconnect_bank_accounts)
            await self.run_step(add_bank_account, req)

            return f"Account {req.account_id} opened"
        except (ActivityError, asyncio.CancelledError):
            # On failure or cancellation, run the compensations in reverse order.
            for compensation in reversed(compensations):
                try:
                    await self.run_step(compensation, req)
                except ActivityError as err:
                    # Log the failure and keep compensating.
                    workflow.logger.error(f"Compensation failed: {err.cause}")
            # Re-raise so the Workflow Execution reports the original failure
            raise

    @staticmethod
    async def run_step(step, req: OpenAccountRequest) -> None:
        await workflow.execute_activity(
            step, req, start_to_close_timeout=timedelta(seconds=10)
        )


# @@@SNIPEND
