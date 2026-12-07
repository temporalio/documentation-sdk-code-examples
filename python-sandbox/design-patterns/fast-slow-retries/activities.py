from temporalio import activity


@activity.defn
async def call_downstream(request: str) -> str:
    """Calls a downstream system that sometimes has brief errors and sometimes long outages."""
    return f"Handled {request}"
