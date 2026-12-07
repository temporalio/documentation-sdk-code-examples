# @@@SNIPSTART python-pattern-delayed-retry-attempt-proportional
from datetime import timedelta

from temporalio import activity
from temporalio.exceptions import ApplicationError

from services import ServiceUnavailableError, downstream_service


@activity.defn
async def process(input: str) -> str:
    attempt = activity.info().attempt

    try:
        return await downstream_service.call(input)
    except ServiceUnavailableError as e:
        # Custom delay: 3 seconds × attempt number (3s, 6s, 9s, …)
        raise ApplicationError(
            f"Service unavailable on attempt {attempt}",
            type="ServiceUnavailable",
            next_retry_delay=timedelta(seconds=3 * attempt),
        ) from e
# @@@SNIPEND
