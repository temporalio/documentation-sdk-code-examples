"""Stand-ins for the services the Activities call.

http_client: an endpoint ending in "/rate-limited/<seconds>" returns 429 with that
Retry-After on its first call, "/rate-limited" returns 429 without the header on
its first call, and every other call returns 200.

downstream_service: fails with ServiceUnavailableError a set number of times.
"""


class Response:
    def __init__(self, status_code: int, text: str = "", headers: dict | None = None) -> None:
        self.status_code = status_code
        self.text = text
        self.headers = headers or {}


class HttpClient:
    def __init__(self) -> None:
        self.calls: list[str] = []

    async def get(self, endpoint: str) -> Response:
        self.calls.append(endpoint)
        first_call = self.calls.count(endpoint) == 1
        parts = endpoint.rstrip("/").split("/")
        if first_call and "rate-limited" in parts:
            index = parts.index("rate-limited")
            headers = {"Retry-After": parts[index + 1]} if index + 1 < len(parts) else {}
            return Response(429, headers=headers)
        return Response(200, text=f"response from {endpoint}")


class ServiceUnavailableError(Exception):
    pass


class DownstreamService:
    def __init__(self) -> None:
        self.failures = 0
        self.calls = 0

    async def call(self, input: str) -> str:
        self.calls += 1
        if self.calls <= self.failures:
            raise ServiceUnavailableError("service unavailable")
        return f"processed {input}"


http_client = HttpClient()
downstream_service = DownstreamService()
