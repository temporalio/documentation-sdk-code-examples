# @@@SNIPSTART python-pattern-eager-workflow-start-starter
# starter.py — starts the Worker in the same process, then executes the Workflow eagerly
import asyncio

from temporalio.client import Client
from temporalio.worker import Worker

from activities import settle_transaction, validate_transaction
from shared import TASK_QUEUE, Transaction, TransactionRequest
from workflows import TransactionWorkflow


async def run_transaction(client: Client) -> Transaction:
    # The Worker must share this process and client for eager dispatch to work.
    async with Worker(
        client,
        task_queue=TASK_QUEUE,
        workflows=[TransactionWorkflow],
        activities=[validate_transaction, settle_transaction],
    ):
        return await client.execute_workflow(
            TransactionWorkflow.run,
            TransactionRequest(amount=100.00, currency="USD"),
            id="eager-workflow-start-demo",
            task_queue=TASK_QUEUE,
            request_eager_start=True,  # Dispatch first WorkflowTask inline
        )


async def main():
    client = await Client.connect("localhost:7233")
    result = await run_transaction(client)
    print(f"Transaction complete: ID={result.id} Status={result.status}")


if __name__ == "__main__":
    asyncio.run(main())
# @@@SNIPEND
