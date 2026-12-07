"""A stand-in for the external service the polling examples check. It reports
PENDING until a set number of checks, then COMPLETED."""


class ExternalService:
    def __init__(self, complete_after: int = 3) -> None:
        self.calls = 0
        self.complete_after = complete_after

    def reset(self, complete_after: int) -> None:
        """Starts counting again and completes on the complete_after-th check."""
        self.calls = 0
        self.complete_after = complete_after

    async def check_status(self) -> str:
        self.calls += 1
        return "COMPLETED" if self.calls >= self.complete_after else "PENDING"


# The instance the polling Activities check.
external_service = ExternalService()
