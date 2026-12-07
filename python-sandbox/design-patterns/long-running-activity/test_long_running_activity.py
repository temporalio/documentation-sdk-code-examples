import asyncio
import dataclasses
import sys

import pytest
from temporalio.testing import ActivityEnvironment

import batch_activities
import cancellation_activities
import progress_activities


@pytest.fixture
def data_file(tmp_path):
    """Writes a file with numbered lines and returns a function that gives its path."""

    def write(n: int) -> str:
        path = tmp_path / f"data-{n}.txt"
        path.write_text("".join(f"line-{i}\n" for i in range(n)))
        return str(path)

    return write


def environment(heartbeat_details=None) -> tuple[ActivityEnvironment, list]:
    env = ActivityEnvironment()
    if heartbeat_details is not None:
        env.info = dataclasses.replace(env.info, heartbeat_details=heartbeat_details)
    heartbeats: list = []
    env.on_heartbeat = lambda *details: heartbeats.append(details[0])
    return env, heartbeats


async def test_cancellation_runs_cleanup_and_reraises(data_file, monkeypatch):
    env, _ = environment()
    processed = []
    cleaned_up = []

    async def process_line(line: str) -> None:
        processed.append(line)
        if len(processed) == 5:
            env.cancel()
        await asyncio.sleep(0)  # Real per-line work does I/O, which is where cancellation arrives

    monkeypatch.setattr(cancellation_activities, "process_line", process_line)
    monkeypatch.setattr(
        cancellation_activities, "cleanup_resources", lambda: cleaned_up.append(True)
    )

    with pytest.raises(asyncio.CancelledError):
        await asyncio.wait_for(
            env.run(cancellation_activities.process_large_file, data_file(1000)), timeout=5
        )
    assert cleaned_up
    assert len(processed) < 1000


async def run_file(activity_fn, path: str, monkeypatch, heartbeat_details=None):
    """Runs a file-processing Activity and returns the lines it processed and the heartbeats it sent."""
    env, heartbeats = environment(heartbeat_details)
    processed: list[str] = []

    async def process_line(line: str) -> None:
        processed.append(line.strip())

    monkeypatch.setattr(sys.modules[activity_fn.__module__], "process_line", process_line)
    await env.run(activity_fn, path)
    return processed, heartbeats


async def test_progress_heartbeats_every_hundred_lines(data_file, monkeypatch):
    processed, heartbeats = await run_file(
        progress_activities.process_large_file, data_file(250), monkeypatch
    )
    assert len(processed) == 250
    assert heartbeats == [100, 200]


async def test_progress_resumes_from_the_last_heartbeat(data_file, monkeypatch):
    processed, _ = await run_file(
        progress_activities.process_large_file, data_file(250), monkeypatch, [200]
    )
    assert len(processed) == 50
    assert processed[0] == "line-200"


async def test_cancellation_example_resumes_from_the_last_heartbeat(data_file, monkeypatch):
    processed, heartbeats = await run_file(
        cancellation_activities.process_large_file, data_file(10), monkeypatch, [5]
    )
    assert processed == ["line-5", "line-6", "line-7", "line-8", "line-9"]
    assert heartbeats == [5, 6, 7, 8, 9]


async def run_batch(monkeypatch, heartbeat_details=None) -> dict:
    async def process_item(item_id: str) -> None:
        if item_id == "b":
            raise RuntimeError("item b failed")

    monkeypatch.setattr(batch_activities, "process_item", process_item)
    env, _ = environment(heartbeat_details)
    return await env.run(batch_activities.process_batch, ["a", "b", "c", "d"])


async def test_batch_counts_processed_and_failed_items(monkeypatch):
    assert await run_batch(monkeypatch) == {"processed_count": 3, "failed_count": 1}


async def test_batch_resumes_after_the_last_processed_id(monkeypatch):
    # A retry gets heartbeat details decoded from JSON, so the saved state is a dict.
    # The previous attempt got through "b", with one success and one failure.
    saved = {"processed_count": 1, "failed_count": 1, "last_processed_id": "b"}
    assert await run_batch(monkeypatch, [saved]) == {"processed_count": 3, "failed_count": 1}
