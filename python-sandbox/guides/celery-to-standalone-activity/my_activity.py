# @@@SNIPSTART python-guide-celery-my-activity
from dataclasses import dataclass
from temporalio import activity


@dataclass
class User:
    user_id: int
    email: str


@dataclass
class WelcomeEmailInput:
    user_id: int


# --- Mock helpers ---------------------------------------------------------
# Stand-ins for your real user lookup and email delivery. Replace these with
# your database query and email provider when you adapt the tutorial.

def get_user(user_id: int) -> User:
    return User(user_id=user_id, email=f"user{user_id}@example.com")


def deliver_email(address: str, subject: str) -> None:
    print(f"Delivering '{subject}' to {address}")
# --------------------------------------------------------------------------


@activity.defn
def send_welcome_email(input: WelcomeEmailInput) -> str:
    user = get_user(input.user_id)
    deliver_email(user.email, "Welcome!")
    return f"sent to {user.email}"
# @@@SNIPEND
