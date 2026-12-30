# @@@SNIPSTART python-guide-gaming-worker
from __future__ import annotations

import asyncio
import concurrent.futures
import logging

from temporalio.client import Client
from temporalio.envconfig import ClientConfig
from temporalio.worker import Worker

from activities import (
    join_game_room,
    leave_game_room,
    process_combat_move,
    record_session_metrics,
    send_player_notification,
    update_leaderboard,
)
from player_workflow import PlayerSessionWorkflow

# Configure logging for the Worker process
logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(name)s: %(message)s",
)


async def main() -> None:
    """Start a Worker that handles player session Workflows."""
    connect_config = ClientConfig.load_client_connect_config()
    connect_config.setdefault("target_host", "localhost:7233")
    logging.info(
        "Connecting to %s, Namespace %s",
        connect_config["target_host"],
        connect_config.get("namespace", "default"),
    )
    client = await Client.connect(**connect_config)

    # Use a ThreadPoolExecutor for synchronous Activities.
    # Size the pool based on expected concurrent Activity executions.
    # Each concurrent Activity occupies one thread.
    with concurrent.futures.ThreadPoolExecutor(
        max_workers=100
    ) as activity_executor:
        worker = Worker(
            client,
            task_queue="player-session-queue",
            workflows=[PlayerSessionWorkflow],
            activities=[
                join_game_room,
                leave_game_room,
                process_combat_move,
                update_leaderboard,
                send_player_notification,
                record_session_metrics,
            ],
            activity_executor=activity_executor,
            # Limit concurrent Workflow Tasks. Each Workflow Task is
            # lightweight (in-memory replay), but limiting concurrency
            # prevents memory pressure under high load.
            max_concurrent_workflow_tasks=200,
            # Limit concurrent Activity executions. Activities perform
            # I/O and consume threads from the executor pool.
            max_concurrent_activities=100,
        )

        logging.info(
            "Worker started on task queue 'player-session-queue'"
        )
        await worker.run()


if __name__ == "__main__":
    asyncio.run(main())
# @@@SNIPEND
