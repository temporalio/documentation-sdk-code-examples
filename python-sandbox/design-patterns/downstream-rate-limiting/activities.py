# @@@SNIPSTART python-pattern-downstream-rate-limiting-activity
from temporalio import activity

from downstream_api import downstream_api


@activity.defn
async def call_api(input: str) -> str:
    return await downstream_api.call(input)
# @@@SNIPEND
