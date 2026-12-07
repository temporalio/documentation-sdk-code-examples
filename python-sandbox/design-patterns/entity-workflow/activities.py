from temporalio import activity
from temporalio.exceptions import ApplicationError

from shared import ProfileData


@activity.defn
async def validate_profile(data: ProfileData) -> None:
    """Rejects a profile whose email address has no "@"."""
    if "@" not in data.email:
        raise ApplicationError(
            f"invalid email address: {data.email}",
            type="InvalidProfile",
            non_retryable=True,
        )
