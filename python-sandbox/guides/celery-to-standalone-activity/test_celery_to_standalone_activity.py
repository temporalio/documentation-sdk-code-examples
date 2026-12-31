"""Runs the guide's scripts against a local dev server.

Each test calls a script's main() the way the guide runs it from the command
line. Client.connect is patched to return the test server's client, so the
scripts run unchanged.
"""

import asyncio
import os
from concurrent.futures import ThreadPoolExecutor

import pytest
from temporalio.client import Client
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

import execute_activity
import execute_activity_with_retry
import inspect_activities
import my_activity
import start_activity
import worker
from my_activity import send_welcome_email

TASK_QUEUE = "email-tasks"


@pytest.fixture
async def env(monkeypatch, tmp_path):
    # Start with no environment configuration, the way a reader's first run
    # does: an empty config file and no TEMPORAL_* environment variables.
    for name in list(os.environ):
        if name.startswith("TEMPORAL_"):
            monkeypatch.delenv(name)
    empty_config = tmp_path / "temporal.toml"
    empty_config.touch()
    monkeypatch.setenv("TEMPORAL_CONFIG_FILE", str(empty_config))

    async with await WorkflowEnvironment.start_local() as env:
        env.connect_calls = []

        async def connect(*args, **kwargs):
            env.connect_calls.append(kwargs)
            return env.client

        monkeypatch.setattr(Client, "connect", connect)
        yield env


def activity_worker(client: Client) -> Worker:
    return Worker(
        client,
        task_queue=TASK_QUEUE,
        activities=[send_welcome_email],
        activity_executor=ThreadPoolExecutor(max_workers=5),
    )


async def test_worker_runs_the_activity(env, capsys):
    # Step 5 and Step 6: the guide's Worker runs the Activity that
    # execute_activity.py waits for.
    worker_task = asyncio.create_task(worker.main())
    try:
        await execute_activity.main()
    finally:
        worker_task.cancel()
        with pytest.raises(asyncio.CancelledError):
            await worker_task
    # With no configuration, both scripts fall back to localhost:7233 and the
    # default Namespace.
    assert env.connect_calls == [{"target_host": "localhost:7233"}] * 2
    out = capsys.readouterr().out
    assert "Worker running..." in out
    assert "Delivering 'Welcome!' to user42@example.com" in out
    assert "Result: sent to user42@example.com" in out


async def test_start_activity_returns_before_the_result(env, capsys):
    # Step 7: start_activity prints "Activity started", then the result.
    async with activity_worker(env.client):
        await start_activity.main()
    out = capsys.readouterr().out
    assert out.index("Activity started") < out.index("Result: sent to user42@example.com")


async def test_retry_policy_retries_a_failing_delivery(env, monkeypatch, capsys):
    # Step 8: if deliver_email raises on its first call, Temporal runs the
    # Activity again under the guide's Retry Policy.
    calls = []
    real_deliver = my_activity.deliver_email

    def flaky_deliver(address: str, subject: str) -> None:
        calls.append(address)
        if len(calls) == 1:
            raise RuntimeError("SMTP server unavailable")
        real_deliver(address, subject)

    monkeypatch.setattr(my_activity, "deliver_email", flaky_deliver)
    async with activity_worker(env.client):
        await execute_activity_with_retry.main()
    assert len(calls) == 2
    assert "Result: sent to user42@example.com" in capsys.readouterr().out


async def test_inspect_lists_three_executions(env, capsys):
    # Step 9: after the scripts from Steps 6, 7, and 8, the list shows three
    # executions, newest first, with welcome-email-42 twice, and a count of 3.
    async with activity_worker(env.client):
        await execute_activity.main()
        await start_activity.main()
        await execute_activity_with_retry.main()
    capsys.readouterr()

    expected = [
        "welcome-email-42 | send_welcome_email | COMPLETED",
        "welcome-email-delay | send_welcome_email | COMPLETED",
        "welcome-email-42 | send_welcome_email | COMPLETED",
        "Total activities: 3",
    ]
    # Visibility is eventually consistent, so wait for all three to show up.
    for _ in range(50):
        await inspect_activities.main()
        lines = capsys.readouterr().out.splitlines()
        if lines == expected:
            break
        await asyncio.sleep(0.2)
    assert lines == expected
