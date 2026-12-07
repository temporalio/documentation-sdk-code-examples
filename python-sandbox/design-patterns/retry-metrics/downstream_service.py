"""A stand-in for the downstream service: fails a set number of times, then succeeds."""

from dataclasses import dataclass


@dataclass
class DownstreamResponse:
    data: str


class DownstreamService:
    def __init__(self) -> None:
        self.failures = 0
        self.calls = 0

    async def call(self, endpoint: str) -> DownstreamResponse:
        self.calls += 1
        if self.calls <= self.failures:
            raise RuntimeError(f"{endpoint} unavailable")
        return DownstreamResponse(data=f"response from {endpoint}")


downstream = DownstreamService()
