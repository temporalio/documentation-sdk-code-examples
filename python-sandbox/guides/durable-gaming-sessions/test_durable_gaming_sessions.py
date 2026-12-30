"""Runs the guide's code against a local dev server.

test_worker_and_starter calls worker.main() and starter.main() the way the
guide runs them from the command line. Client.connect is patched to return the
test server's client, so the scripts run unchanged. The other tests drive the
Workflow directly to check behavior the guide describes but the starter doesn't
exercise.
"""

import asyncio
import dataclasses
import os
from concurrent.futures import ThreadPoolExecutor

import pytest
from temporalio.client import Client, WorkflowHandle
from temporalio.common import SearchAttributeKey
from temporalio.testing import ActivityEnvironment, WorkflowEnvironment
from temporalio.worker import UnsandboxedWorkflowRunner, Worker

import activities
import player_workflow
import starter
import worker
from models import CombatMoveRequest, LeaderboardEntry, MoveType, PlayerState
from player_workflow import PlayerSessionWorkflow

TASK_QUEUE = "player-session-queue"

# Phase 6 registers these on the Temporal Service.
SEARCH_ATTRIBUTES = [
    SearchAttributeKey.for_keyword("PlayerStatus"),
    SearchAttributeKey.for_keyword("CurrentRoom"),
    SearchAttributeKey.for_int("PlayerLevel"),
]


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

    async with await WorkflowEnvironment.start_local(
        search_attributes=SEARCH_ATTRIBUTES
    ) as env:
        env.connect_calls = []

        async def connect(*args, **kwargs):
            env.connect_calls.append(kwargs)
            return env.client

        monkeypatch.setattr(Client, "connect", connect)
        yield env


def session_worker(client: Client, **kwargs) -> Worker:
    return Worker(
        client,
        task_queue=TASK_QUEUE,
        workflows=[PlayerSessionWorkflow],
        activities=[
            activities.join_game_room,
            activities.leave_game_room,
            activities.process_combat_move,
            activities.update_leaderboard,
            activities.send_player_notification,
            activities.record_session_metrics,
        ],
        activity_executor=ThreadPoolExecutor(max_workers=10),
        **kwargs,
    )


async def start_session(client: Client, player_id: str) -> WorkflowHandle:
    return await client.start_workflow(
        PlayerSessionWorkflow.run,
        PlayerState(player_id=player_id, display_name=player_id.title()),
        id=f"player-session-{player_id}",
        task_queue=TASK_QUEUE,
    )


async def wait_for_state(handle: WorkflowHandle, done) -> PlayerState:
    # Signals are processed asynchronously, so poll the Query until the
    # state reaches what the test expects.
    for _ in range(100):
        state = await handle.query(PlayerSessionWorkflow.get_player_state)
        if done(state):
            return state
        await asyncio.sleep(0.1)
    return state


async def test_worker_and_starter(env, capsys):
    # Phase 4 and Phase 5: Alice joins dungeon-7 and attacks Bob. The attack
    # deals 25 damage and earns 10 XP, so her score is 35 after 2 actions.
    worker_task = asyncio.create_task(worker.main())
    try:
        await starter.main()
        alice = env.client.get_workflow_handle("player-session-alice")
        bob = env.client.get_workflow_handle("player-session-bob")
        assert await alice.result() == "Player alice session ended"
        assert await bob.result() == "Player bob session ended"
    finally:
        worker_task.cancel()
        with pytest.raises(asyncio.CancelledError):
            await worker_task
    # With no configuration, both scripts fall back to localhost:7233 and the
    # default Namespace.
    assert env.connect_calls == [{"target_host": "localhost:7233"}] * 2
    out = capsys.readouterr().out
    for line in [
        "Started session for Alice the Brave (alice)",
        "Started session for Bob the Bold (bob)",
        "Player: Alice the Brave",
        "  Status: in_room",
        "  Health: 100/100",
        "  Level: 1",
        "  Score: 35",
        "  XP: 10",
        "  Room: Room dungeon-7",
        "  Inventory: 2 item(s)",
        "  Total actions: 2",
    ]:
        assert line + "\n" in out


async def test_duplicate_signals_are_dropped(env):
    # Phase 3: a repeated event_id and a repeated room don't run twice.
    async with session_worker(env.client):
        handle = await start_session(env.client, "carol")
        move = CombatMoveRequest(move_type=MoveType.ATTACK, event_id="move-1")
        await handle.signal(PlayerSessionWorkflow.join_room, "dungeon-7")
        await handle.signal(PlayerSessionWorkflow.join_room, "dungeon-7")
        await handle.signal(PlayerSessionWorkflow.execute_move, move)
        await handle.signal(PlayerSessionWorkflow.execute_move, move)
        state = await wait_for_state(handle, lambda s: s.total_actions_count >= 2)
        # Give a duplicate time to be processed if it wasn't dropped.
        await asyncio.sleep(1)
        state = await handle.query(PlayerSessionWorkflow.get_player_state)
        assert state.total_actions_count == 2
        assert state.score == 35
        await handle.signal(PlayerSessionWorkflow.logout)
        await handle.result()


async def test_search_attribute_queries(env):
    # Phase 6: the list Queries find players by status, room, and level.
    async with session_worker(env.client):
        dave = await start_session(env.client, "dave")
        erin = await start_session(env.client, "erin")
        await dave.signal(PlayerSessionWorkflow.join_room, "dungeon-7")
        await wait_for_state(dave, lambda s: s.current_room is not None)
        await wait_for_state(erin, lambda s: s.status.value == "online")

        async def ids(query: str) -> set[str]:
            return {wf.id async for wf in env.client.list_workflows(query)}

        query = 'PlayerStatus = "in_room" AND CurrentRoom = "dungeon-7"'
        # Visibility is eventually consistent, so wait for the upsert to show up.
        for _ in range(50):
            if await ids(query) == {"player-session-dave"}:
                break
            await asyncio.sleep(0.2)
        assert await ids(query) == {"player-session-dave"}
        assert await ids("PlayerLevel >= 10") == set()

        for handle in (dave, erin):
            await handle.signal(PlayerSessionWorkflow.logout)
            await handle.result()


async def test_continue_as_new_carries_state(env, monkeypatch):
    # Phase 3: past the threshold, the Workflow continues as new with the same
    # Workflow ID, keeps the lifetime total, and resets the session count.
    # The sandbox reloads player_workflow, so run unsandboxed to lower the
    # threshold from 10,000 Events.
    monkeypatch.setattr(player_workflow, "CONTINUE_AS_NEW_THRESHOLD", 20)
    async with session_worker(
        env.client, workflow_runner=UnsandboxedWorkflowRunner()
    ):
        handle = await start_session(env.client, "frank")
        first_run_id = (await handle.describe()).run_id
        for i in range(3):
            await handle.signal(
                PlayerSessionWorkflow.execute_move,
                CombatMoveRequest(move_type=MoveType.ATTACK, event_id=f"m{i}"),
            )
            await wait_for_state(handle, lambda s: s.total_actions_count > i)
        state = await handle.query(PlayerSessionWorkflow.get_player_state)
        assert (await handle.describe()).run_id != first_run_id
        assert state.total_actions_count == 3
        assert state.session_actions_count < state.total_actions_count
        assert state.score == 3 * 35
        await handle.signal(PlayerSessionWorkflow.logout)
        await handle.result()


def test_batch_leaderboard_update_resumes_from_heartbeat():
    # Phase 7: a retry reads the last Heartbeat and skips entries already done.
    entries = [LeaderboardEntry(player_id=f"p{i}", score=i) for i in range(5)]
    heartbeats = []

    env = ActivityEnvironment()
    env.on_heartbeat = lambda *details: heartbeats.append(details[0])
    assert env.run(activities.process_batch_leaderboard_update, entries) == 5
    assert heartbeats == [1, 2, 3, 4, 5]

    heartbeats.clear()
    env.info = dataclasses.replace(env.info, heartbeat_details=[3])
    assert env.run(activities.process_batch_leaderboard_update, entries) == 5
    assert heartbeats == [4, 5]
