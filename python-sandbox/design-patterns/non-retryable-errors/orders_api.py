"""A stand-in for the orders HTTP API. Order IDs choose the response:
"missing" returns 404, "invalid" returns 422, "flaky" returns 503 once and then
200, and anything else returns 200."""


class HTTPError(Exception):
    pass


class Response:
    def __init__(self, status_code: int, body: dict) -> None:
        self.status_code = status_code
        self._body = body

    def json(self) -> dict:
        return self._body

    def raise_for_status(self) -> None:
        if self.status_code >= 400:
            raise HTTPError(f"HTTP {self.status_code}")


class OrdersClient:
    def __init__(self) -> None:
        self.requests: list[str] = []

    async def post(self, path: str) -> Response:
        self.requests.append(path)
        order_id = path.split("/")[2]
        if order_id == "missing":
            return Response(404, {})
        if order_id == "invalid":
            return Response(422, {"detail": "quantity must be positive"})
        if order_id == "flaky" and self.requests.count(path) == 1:
            return Response(503, {})
        return Response(200, {"confirmation_id": f"conf-{order_id}"})


http_client = OrdersClient()
