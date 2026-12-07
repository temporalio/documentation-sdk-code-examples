# @@@SNIPSTART python-pattern-delayed-callback-async-completion
from temporalio import activity
from temporalio.client import Client

import external_service
from shared import JobInput


@activity.defn
async def submit_job(input: JobInput) -> str:
    """Submit job to external system and return immediately.
    The activity completes asynchronously when the callback arrives."""

    # Get the task token — this is the claim ticket
    task_token = activity.info().task_token

    # Submit the job to the external system, persisting the task token
    # so your callback handler can retrieve it later
    job_id = await external_service.submit(
        payload=input.payload,
        callback_url="https://your-api.example.com/callback",
        task_token_hex=task_token.hex(),  # store alongside job_id
    )
    activity.logger.info(f"Job {job_id} submitted; waiting for async callback")

    # Tell Temporal not to mark the activity complete on return; the external
    # callback will complete it later using the task token.
    activity.raise_complete_async()


# In your webhook callback handler (e.g., FastAPI route):
async def handle_callback(client: Client, result: str, task_token_hex: str) -> None:
    token = bytes.fromhex(task_token_hex)
    handle = client.get_async_activity_handle(task_token=token)
    await handle.complete(result)
    # Workflow resumes with `result` immediately
# @@@SNIPEND
