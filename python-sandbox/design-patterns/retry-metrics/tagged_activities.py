from temporalio import activity

from activities import ALERT_THRESHOLD
from downstream_service import downstream


@activity.defn
async def call_downstream_service_with_tags(endpoint: str) -> str:
    """call_downstream_service, with tags on the metric."""
    info = activity.info()

    # @@@SNIPSTART python-pattern-retry-metrics-tags
    if info.attempt > ALERT_THRESHOLD:
        meter = activity.metric_meter()
        meter.create_counter(
            "high_activity_error_count",
            "Activity has exceeded the failure attempt threshold",
        ).add(1, {"activity_type": info.activity_type, "endpoint": endpoint})
    # @@@SNIPEND

    response = await downstream.call(endpoint)
    return response.data
