from temporalio import activity

from service import external_service


@activity.defn
async def do_poll() -> str:
    """Checks the service once and returns its current status."""
    return await external_service.check_status()
