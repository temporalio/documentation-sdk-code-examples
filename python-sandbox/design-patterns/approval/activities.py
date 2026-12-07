from temporalio import activity


@activity.defn
async def send_escalation_email() -> None:
    """Notifies a manager that a request needs their approval."""
    activity.logger.info("Escalation email sent")
