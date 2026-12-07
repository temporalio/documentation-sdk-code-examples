from dataclasses import dataclass


@dataclass
class ProfileData:
    """The user profile an update_profile Update sets."""

    name: str
    email: str
