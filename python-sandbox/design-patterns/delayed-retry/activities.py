# @@@SNIPSTART python-pattern-delayed-retry-rate-limited
from datetime import timedelta

from temporalio import activity
from temporalio.exceptions import ApplicationError

from services import http_client


@activity.defn
async def call_api(endpoint: str) -> str:
    response = await http_client.get(endpoint)

    if response.status_code == 429:
        retry_after = response.headers.get("Retry-After")
        if retry_after is not None:
            raise ApplicationError(
                f"Rate limited — retrying after {retry_after}s",
                type="RateLimitError",
                next_retry_delay=timedelta(seconds=int(retry_after)),
            )
        raise ApplicationError(
            "Rate limited — retrying per RetryPolicy", type="RateLimitError"
        )

    return response.text
# @@@SNIPEND
