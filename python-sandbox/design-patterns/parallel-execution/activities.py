from temporalio import activity
from temporalio.exceptions import ApplicationError


@activity.defn
async def process(item: str) -> str:
    """Items that start with "invalid" fail without retrying, so the
    error-handling example has a failure to report."""
    if item.startswith("invalid"):
        raise ApplicationError(
            f"cannot process {item}", type="InvalidItem", non_retryable=True
        )
    return f"processed {item}"
