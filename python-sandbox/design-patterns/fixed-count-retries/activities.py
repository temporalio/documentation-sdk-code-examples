from temporalio import activity


@activity.defn
async def charge_payment_api(order_id: str) -> str:
    """Calls a paid payment API. Each attempt costs money."""
    return f"Charged order {order_id}"


@activity.defn
async def send_welcome_email(user_id: str) -> str:
    """Sends an email. A second attempt would send a duplicate."""
    return f"Welcome email sent to {user_id}"
