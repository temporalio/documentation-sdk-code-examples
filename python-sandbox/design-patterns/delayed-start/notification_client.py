# @@@SNIPSTART python-pattern-delayed-start-notification-client
import uuid
from datetime import timedelta

from temporalio.client import Client, WorkflowHandle

from shared import TASK_QUEUE
from workflows import NotificationWorkflow


async def schedule_notification(client: Client) -> WorkflowHandle:
    handle = await client.start_workflow(
        NotificationWorkflow.run,
        "Your trial expires soon",
        id=f"notification-{uuid.uuid4()}",
        task_queue=TASK_QUEUE,
        start_delay=timedelta(hours=1),
    )
    return handle
# @@@SNIPEND
