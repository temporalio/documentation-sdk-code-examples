import asyncio
import uuid

from temporalio.client import Client, WorkflowFailureError
from temporalio.envconfig import ClientConfig

from shared import TASK_QUEUE, OpenAccountRequest
from workflows import OpenAccountWorkflow


async def main() -> None:
    connect_config = ClientConfig.load_client_connect_config()
    connect_config.setdefault("target_host", "localhost:7233")
    client = await Client.connect(**connect_config)

    account_id = f"acct-{uuid.uuid4().hex[:6]}"
    handle = await client.start_workflow(
        OpenAccountWorkflow.run,
        OpenAccountRequest(
            account_id=account_id,
            address="1 Main St",
            client_email="client@example.com",
            bank_account_id=f"bank-{uuid.uuid4().hex[:6]}",
        ),
        id=f"open-account-{account_id}",
        task_queue=TASK_QUEUE,
    )
    print(f"Started Workflow {handle.id}", flush=True)

    try:
        print(await handle.result())
    except WorkflowFailureError as err:
        # This sample fails on purpose, so report the failure instead of crashing.
        # The cause chain is ActivityError -> ApplicationError; report the root cause.
        cause = err.cause
        while getattr(cause, "cause", None) is not None:
            cause = cause.cause
        print(f"Workflow failed after compensating: {cause.message}")


if __name__ == "__main__":
    asyncio.run(main())
