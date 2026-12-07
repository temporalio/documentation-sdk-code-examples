import asyncio
import json
import threading
import uuid
from datetime import timedelta
from http.server import BaseHTTPRequestHandler, HTTPServer

import pytest
import pytest_asyncio
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

import external_service
from activities import process_payment, send_webhook_callback
from async_completion_activities import handle_callback, submit_job
from delayed_callback_workflow import DelayedCallbackWorkflow
from job_workflow import JobWorkflow
from shared import TASK_QUEUE, CallbackInput, JobInput, OrderInput
from starter import send_webhook
from workflows import OrderWorkflow


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def env():
    async with await WorkflowEnvironment.start_time_skipping() as env:
        async with Worker(
            env.client,
            task_queue=TASK_QUEUE,
            workflows=[OrderWorkflow, DelayedCallbackWorkflow, JobWorkflow],
            activities=[process_payment, send_webhook_callback, submit_job],
        ):
            yield env


@pytest.fixture
def callback_server():
    """A local HTTP server that records the bodies POSTed to it."""
    received: list[dict] = []

    class Handler(BaseHTTPRequestHandler):
        def do_POST(self):
            body = self.rfile.read(int(self.headers["Content-Length"]))
            received.append(json.loads(body))
            self.send_response(200)
            self.end_headers()

        def log_message(self, *args):
            pass

    server = HTTPServer(("127.0.0.1", 0), Handler)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    yield f"http://127.0.0.1:{server.server_port}/callback", received
    server.shutdown()


@pytest.mark.asyncio(loop_scope="module")
async def test_inbound_webhook_starts_the_order_and_delivers_the_payment(env):
    result = await send_webhook(env.client)
    assert result.startswith("Payment pay-") and result.endswith("processed for 99.99")


@pytest.mark.asyncio(loop_scope="module")
async def test_order_times_out_without_a_payment(env):
    result = await env.client.execute_workflow(
        OrderWorkflow.run,
        OrderInput(order_id="o-1", amount=10),
        id=f"order-{uuid.uuid4()}",
        task_queue=TASK_QUEUE,
    )
    assert result == "Order o-1: timed out waiting for payment"


@pytest.mark.asyncio(loop_scope="module")
async def test_outbound_callback_fires_after_the_delay(env, callback_server):
    url, received = callback_server
    start = await env.get_current_time()
    handle = await env.client.start_workflow(
        DelayedCallbackWorkflow.run,
        CallbackInput(callback_url=url, data="order shipped", delay_seconds=3600),
        id=f"callback-{uuid.uuid4()}",
        task_queue=TASK_QUEUE,
    )
    await env.sleep(timedelta(minutes=30))
    assert received == []  # Still sleeping

    assert await handle.result() == "Callback delivered with HTTP 200"
    assert received == [{"data": "order shipped"}]
    assert await env.get_current_time() - start >= timedelta(hours=1)


@pytest.mark.asyncio(loop_scope="module")
async def test_callback_completes_the_activity_with_its_result(env):
    external_service.task_tokens.clear()
    handle = await env.client.start_workflow(
        JobWorkflow.run, JobInput(payload="train model"), id=f"job-{uuid.uuid4()}", task_queue=TASK_QUEUE
    )
    # Wait for submit_job to record its task token.
    async with asyncio.timeout(10):
        while not external_service.task_tokens:
            await asyncio.sleep(0.1)
    [(job_id, token_hex)] = external_service.task_tokens.items()

    await handle_callback(env.client, "model trained", token_hex)

    assert await handle.result() == "model trained"
