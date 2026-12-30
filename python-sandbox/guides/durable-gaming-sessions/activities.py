# @@@SNIPSTART python-guide-gaming-activities
from __future__ import annotations

import uuid
from dataclasses import replace

from temporalio import activity

from models import (
    CombatMoveRequest,
    CombatMoveResult,
    InventoryItem,
    LeaderboardEntry,
    MoveType,
    RoomInfo,
)


@activity.defn
def join_game_room(player_id: str, room_id: str) -> RoomInfo:
    """Join a game room and return room information.

    In a production system, this Activity would call the game room
    microservice API to register the player in the room. The player_id
    serves as an idempotency key: joining the same room twice is a
    no-op that returns the current room state.
    """
    activity.logger.info(
        f"Player {player_id} joining room {room_id}"
    )
    # Production: call game room service API
    # room_service.join(player_id=player_id, room_id=room_id)
    return RoomInfo(
        room_id=room_id,
        room_name=f"Room {room_id}",
        player_count=5,
        max_players=20,
    )


@activity.defn
def leave_game_room(player_id: str, room_id: str) -> None:
    """Remove a player from a game room.

    Idempotent: leaving a room you are not in is a no-op.
    """
    activity.logger.info(
        f"Player {player_id} leaving room {room_id}"
    )
    # Production: call game room service API
    # room_service.leave(player_id=player_id, room_id=room_id)


@activity.defn
def process_combat_move(
    player_id: str, move: CombatMoveRequest
) -> CombatMoveResult:
    """Process a combat move and return the result.

    This Activity calls the game logic service to resolve the combat
    action. The combination of player_id and a server-assigned move
    identifier ensures idempotency.
    """
    activity.logger.info(
        f"Player {player_id} executing {move.move_type.value}"
        f" targeting {move.target_player_id}"
    )
    # Production: call game logic service
    # result = combat_service.resolve_move(player_id, move)
    damage = 25 if move.move_type == MoveType.ATTACK else 0
    healing = 15 if move.move_type == MoveType.HEAL else 0
    xp = 10

    return CombatMoveResult(
        damage_dealt=damage,
        damage_received=0,
        xp_earned=xp,
        move_description=(
            f"{move.move_type.value} executed"
            f"{' against ' + move.target_player_id if move.target_player_id else ''}"
        ),
    )


@activity.defn
def update_leaderboard(entry: LeaderboardEntry) -> LeaderboardEntry:
    """Update the leaderboard with the player's current score.

    Uses the player_id as an upsert key so that repeated calls with the
    same score do not create duplicate entries.
    """
    activity.logger.info(
        f"Updating leaderboard for {entry.player_id} "
        f"with score {entry.score}"
    )
    # Production: upsert into leaderboard database
    # db.leaderboard.upsert(player_id=entry.player_id, score=entry.score)
    return replace(entry, rank=42)


@activity.defn
def send_player_notification(
    target_player_id: str, message: str
) -> None:
    """Send a push notification to a player.

    Notifications are delivered through an external push service.
    The message includes a client-generated identifier for deduplication.
    """
    activity.logger.info(
        f"Sending notification to {target_player_id}: {message}"
    )
    # Production: call push notification service
    # push_service.send(player_id=target_player_id, message=message)


@activity.defn
def record_session_metrics(
    player_id: str,
    total_actions: int,
    session_duration_minutes: int,
) -> None:
    """Record session metrics to the analytics system.

    Called during Continue-As-New to capture session telemetry.
    Uses an append-only metrics store, so duplicate writes are harmless.
    """
    activity.logger.info(
        f"Recording session metrics for {player_id}: "
        f"{total_actions} actions, {session_duration_minutes} min"
    )
    # Production: write to metrics/analytics pipeline
    # analytics.record_session(player_id, total_actions, duration)
# @@@SNIPEND


# @@@SNIPSTART python-guide-gaming-batch-leaderboard-activity
@activity.defn
def process_batch_leaderboard_update(
    entries: list[LeaderboardEntry],
) -> int:
    """Process a large batch of leaderboard updates with heartbeating.

    This Activity processes entries one at a time and heartbeats after
    each entry with the index of the last processed entry. If the Worker
    fails mid-batch, the next attempt reads the heartbeat payload and
    resumes from where processing stopped.

    Configure this Activity with a heartbeat_timeout of 30 seconds.
    The SDK throttles heartbeat calls, so calling activity.heartbeat()
    on every iteration is safe and does not overload the Temporal Service.
    """
    heartbeat_details = activity.info().heartbeat_details
    start_index = heartbeat_details[0] if heartbeat_details else 0

    processed_count = start_index
    for i in range(start_index, len(entries)):
        entry = entries[i]
        # Production: upsert into leaderboard database
        activity.logger.info(
            f"Processing leaderboard entry {i + 1}/{len(entries)} "
            f"for player {entry.player_id}"
        )
        processed_count += 1

        # Heartbeat with progress. The heartbeat payload (the current
        # index) is available to the next attempt if this attempt fails.
        activity.heartbeat(processed_count)

    return processed_count
# @@@SNIPEND
