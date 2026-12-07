# @@@SNIPSTART python-pattern-polling-infrequent-activity
from temporalio import activity
from temporalio.exceptions import ApplicationError

from service import external_service


@activity.defn
async def do_poll() -> str:
    result = await external_service.check_status()

    if result != "COMPLETED":
        raise ApplicationError("Service not ready, will retry")

    return result
# @@@SNIPEND
