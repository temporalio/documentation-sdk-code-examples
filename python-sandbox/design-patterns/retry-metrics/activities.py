# @@@SNIPSTART python-pattern-retry-metrics-activity
from temporalio import activity

from downstream_service import downstream

ALERT_THRESHOLD = 5


@activity.defn
async def call_downstream_service(endpoint: str) -> str:
    info = activity.info()

    if info.attempt > ALERT_THRESHOLD:
        meter = activity.metric_meter()
        meter.create_counter(
            "high_activity_error_count",
            "Activity has exceeded the failure attempt threshold",
        ).add(1)

    # Attempt the actual work — raises on failure, triggering a retry
    response = await downstream.call(endpoint)
    return response.data
# @@@SNIPEND
