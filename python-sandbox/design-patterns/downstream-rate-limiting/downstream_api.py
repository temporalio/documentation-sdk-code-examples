"""Stands in for a downstream service with a requests-per-second limit."""

import time


class DownstreamApi:
    def __init__(self) -> None:
        # When each request arrived, from time.monotonic().
        self.request_times: list[float] = []

    async def call(self, input: str) -> str:
        self.request_times.append(time.monotonic())
        return f"response to {input}"


downstream_api = DownstreamApi()
