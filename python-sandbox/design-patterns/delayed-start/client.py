# @@@SNIPSTART python-pattern-delayed-start-client
from datetime import timedelta

from temporalio.client import Client, WorkflowHandle

from shared import TASK_QUEUE, WORKFLOW_ID
from workflows import DelayedStartWorkflow


async def start_delayed_workflow(client: Client) -> WorkflowHandle:
    handle = await client.start_workflow(
        DelayedStartWorkflow.run,
        id=WORKFLOW_ID,
        task_queue=TASK_QUEUE,
        start_delay=timedelta(seconds=30),
    )
    # Created now, executes in 30 seconds
    return handle
# @@@SNIPEND
