# @@@SNIPSTART python-guide-gaming-player-workflow
from __future__ import annotations

import asyncio
from datetime import timedelta

from temporalio import workflow
from temporalio.common import RetryPolicy, SearchAttributeKey

with workflow.unsafe.imports_passed_through():
    from activities import (
        join_game_room,
        leave_game_room,
        process_combat_move,
        record_session_metrics,
        send_player_notification,
        update_leaderboard,
    )
    from models import (
        CombatMoveRequest,
        CombatMoveResult,
        InventoryItem,
        LeaderboardEntry,
        PlayerState,
        PlayerStatus,
    )


# Search Attribute keys for operational visibility
PLAYER_STATUS_KEY = SearchAttributeKey.for_keyword("PlayerStatus")
CURRENT_ROOM_KEY = SearchAttributeKey.for_keyword("CurrentRoom")
PLAYER_LEVEL_KEY = SearchAttributeKey.for_int("PlayerLevel")

# Threshold for triggering Continue-As-New.
# Each Signal/Update handler execution and each Activity execution
# generates Events in the history. A conservative threshold of
# 10,000 events provides ample headroom below the 51,200 limit.
CONTINUE_AS_NEW_THRESHOLD = 10_000

# Default Retry Policy for Activities in this Workflow.
DEFAULT_RETRY_POLICY = RetryPolicy(
    initial_interval=timedelta(seconds=1),
    backoff_coefficient=2.0,
    maximum_interval=timedelta(seconds=30),
    maximum_attempts=5,
)


@workflow.defn
class PlayerSessionWorkflow:
    """Actor Workflow representing a single player's game session.

    This Workflow is the player's durable, autonomous agent in the game
    backend. It maintains the player's state and actively performs
    operations by executing Activities. External systems interact with
    it through Signals (fire-and-forget commands), Updates (synchronous
    request-response), and Queries (read-only state inspection).

    Unlike an Entity Workflow that passively holds state, this Actor
    Workflow takes action: it joins game rooms, executes combat moves,
    updates leaderboards, and sends notifications.
    These side effects are all executed through Activities.

    Lifecycle:
    1. The Workflow starts when a player logs in.
    2. It enters a main loop that waits for Signals and Updates.
    3. It carries forward state through Continue-As-New cycles.
    4. It completes when the player explicitly logs out.
    """

    def __init__(self) -> None:
        # Pending action queues. Signal handlers append to these queues,
        # and the main loop processes them. This serializes action
        # processing and avoids concurrent Activity executions that
        # could conflict with each other.
        self._pending_room_joins: list[str] = []
        self._pending_moves: list[CombatMoveRequest] = []
        self._pending_notifications: list[str] = []
        self._shutdown_requested: bool = False
        self._state: PlayerState | None = None
        # In-memory set for Signal deduplication within this execution.
        # Temporal delivers Signals at least once, so the same Signal may
        # arrive more than once. This set catches duplicates that arrive
        # within the same Execution. It is not persisted across
        # Continue-As-New transitions, which is acceptable: the window
        # for a delayed duplicate to span a CAN boundary is very small.
        self._seen_move_ids: set[str] = set()

    # ──────────────────────────────────────────────
    # Signals: fire-and-forget commands from clients
    # ──────────────────────────────────────────────

    @workflow.signal
    async def join_room(self, room_id: str) -> None:
        """Request the player to join a game room.

        The Signal handler appends the room identifier to a queue. The
        main loop picks it up and executes the join_game_room Activity.
        This pattern ensures that room joins are processed serially,
        preventing race conditions where a player could be in two rooms.

        If the room is already queued or is the player's
        current room, the Signal is silently dropped. If the caller
        needs confirmation that the join succeeded, use an Update instead.
        """
        if room_id in self._pending_room_joins:
            return
        if (
            self._state is not None
            and self._state.current_room is not None
            and self._state.current_room.room_id == room_id
        ):
            return
        self._pending_room_joins.append(room_id)

    @workflow.signal
    async def execute_move(self, move: CombatMoveRequest) -> None:
        """Request the player to execute a combat move.

        Moves are queued and processed in order by the main loop.
        Callers must supply a unique event_id for deduplication. Without
        one, duplicate Signals cannot be detected and may result in
        double-processing. If at-most-once execution or a result is
        required, use an Update instead of a Signal.
        """
        if move.event_id:
            if move.event_id in self._seen_move_ids:
                return
            self._seen_move_ids.add(move.event_id)
        self._pending_moves.append(move)

    @workflow.signal
    async def receive_notification(self, message: str) -> None:
        """Receive a notification from another player or the game system.

        Notifications are stored in the player's state and can be
        retrieved through the get_player_state Query.
        """
        if self._state is not None:
            self._state.pending_notifications.append(message)

    @workflow.signal
    async def logout(self) -> None:
        """Request the player to log out and end the session."""
        self._shutdown_requested = True

    # ──────────────────────────────────────────────
    # Queries: read-only state inspection
    # ──────────────────────────────────────────────

    @workflow.query
    def get_player_state(self) -> PlayerState | None:
        """Return the complete player state.

        Queries are read-only and must not modify Workflow state.
        They execute synchronously on the Worker and return immediately.
        Game clients can poll this Query to display inventory, health,
        score, and pending notifications.
        """
        return self._state

    @workflow.query
    def get_status(self) -> str:
        """Return the player's current status as a string."""
        if self._state is None:
            return PlayerStatus.OFFLINE.value
        return self._state.status.value

    @workflow.query
    def get_inventory(self) -> list[InventoryItem]:
        """Return the player's current inventory."""
        if self._state is None:
            return []
        return self._state.inventory

    # ──────────────────────────────────────────────
    # Main Workflow logic
    # ──────────────────────────────────────────────

    @workflow.run
    async def run(self, state: PlayerState) -> str:
        """Main entry point for the Player Actor Workflow.

        This method initializes state and enters a loop that processes
        queued actions and checks for Continue-As-New conditions. The
        loop runs indefinitely until the player logs out or the
        session is terminated.

        Args:
            state: The player's state. On the first execution, this is
                the initial state. On Continue-As-New, this is the state
                carried forward from the previous execution.
        """
        self._state = state
        self._state.status = PlayerStatus.ONLINE

        # Update Search Attributes so operators can find this player
        self._upsert_search_attributes()

        workflow.logger.info(
            f"Player session started for {state.player_id} "
            f"(total actions: {state.total_actions_count})"
        )

        # Main event loop: process queued actions until shutdown
        while not self._shutdown_requested:
            # Wait for any pending action or a shutdown request.
            # The timeout ensures we periodically check the Event
            # History length even during idle periods.
            try:
                await workflow.wait_condition(
                    lambda: (
                        bool(self._pending_room_joins)
                        or bool(self._pending_moves)
                        or self._shutdown_requested
                    ),
                    timeout=timedelta(minutes=5),
                )
            except asyncio.TimeoutError:
                # No actions for 5 minutes. Check Continue-As-New
                # threshold and loop again.
                pass

            # Process all pending room joins
            await self._process_room_joins()

            # Process all pending combat moves
            await self._process_combat_moves()

            # Check whether Event History is approaching the limit
            if self._should_continue_as_new():
                await self._perform_continue_as_new()
                # continue_as_new raises an exception that exits the method
                return ""  # unreachable, but satisfies the type checker

        # Shutdown path: player logged out
        await self._handle_logout()

        return f"Player {state.player_id} session ended"

    # ──────────────────────────────────────────────
    # Private helper methods
    # ──────────────────────────────────────────────

    async def _process_room_joins(self) -> None:
        """Process all pending room join requests."""
        while self._pending_room_joins:
            room_id = self._pending_room_joins.pop(0)

            # Leave the current room first if the player is already in one
            if self._state.current_room is not None:
                await workflow.execute_activity(
                    leave_game_room,
                    args=[
                        self._state.player_id,
                        self._state.current_room.room_id,
                    ],
                    start_to_close_timeout=timedelta(seconds=30),
                    retry_policy=DEFAULT_RETRY_POLICY,
                )

            # Join the new room. This Activity calls the game room
            # service, which is a real-world side effect. This is
            # what makes this an Actor Workflow, not an Entity Workflow.
            room_info = await workflow.execute_activity(
                join_game_room,
                args=[self._state.player_id, room_id],
                start_to_close_timeout=timedelta(seconds=30),
                retry_policy=DEFAULT_RETRY_POLICY,
            )

            self._state.current_room = room_info
            self._state.status = PlayerStatus.IN_ROOM
            self._increment_action_count()
            self._upsert_search_attributes()

            workflow.logger.info(
                f"Player {self._state.player_id} joined room "
                f"{room_info.room_name}"
            )

    async def _process_combat_moves(self) -> None:
        """Process all pending combat moves in order."""
        while self._pending_moves:
            move = self._pending_moves.pop(0)
            self._state.status = PlayerStatus.IN_COMBAT

            # Execute the combat move. This Activity calls the game
            # logic service to resolve damage, XP, and other effects.
            result: CombatMoveResult = await workflow.execute_activity(
                process_combat_move,
                args=[self._state.player_id, move],
                start_to_close_timeout=timedelta(seconds=30),
                retry_policy=DEFAULT_RETRY_POLICY,
            )

            # Apply the results to the player's state
            self._state.xp += result.xp_earned
            self._state.health = max(
                0,
                min(
                    self._state.max_health,
                    self._state.health - result.damage_received,
                ),
            )
            self._state.score += result.damage_dealt + result.xp_earned

            # Check for level up (every 100 XP)
            new_level = (self._state.xp // 100) + 1
            if new_level > self._state.level:
                self._state.level = new_level
                workflow.logger.info(
                    f"Player {self._state.player_id} reached "
                    f"level {new_level}"
                )

            # Update the leaderboard. This is another real-world side
            # effect: the leaderboard is an external system that other
            # players and the game client query.
            await workflow.execute_activity(
                update_leaderboard,
                LeaderboardEntry(
                    player_id=self._state.player_id,
                    score=self._state.score,
                ),
                start_to_close_timeout=timedelta(seconds=30),
                retry_policy=DEFAULT_RETRY_POLICY,
            )

            # Notify the target player of the incoming attack.
            # This demonstrates cross-actor communication: one Actor
            # Workflow triggers an Activity that sends a message to
            # another player's session via an external push service.
            if move.target_player_id:
                await workflow.execute_activity(
                    send_player_notification,
                    args=[
                        move.target_player_id,
                        f"{self._state.display_name} attacked you "
                        f"for {result.damage_dealt} damage "
                        f"({result.move_description})",
                    ],
                    start_to_close_timeout=timedelta(seconds=10),
                    retry_policy=DEFAULT_RETRY_POLICY,
                )

            self._increment_action_count()
            self._state.status = (
                PlayerStatus.IN_ROOM
                if self._state.current_room
                else PlayerStatus.ONLINE
            )

    def _should_continue_as_new(self) -> bool:
        """Check whether the Event History is approaching the limit."""
        current_length = workflow.info().get_current_history_length()
        return current_length > CONTINUE_AS_NEW_THRESHOLD

    async def _perform_continue_as_new(self) -> None:
        """Execute Continue-As-New with the current player state.

        Before continuing, this method:
        1. Waits for all in-progress Signal and Update handlers to finish.
        2. Records session metrics to the analytics system.
        3. Resets the session-level action counter.
        """
        workflow.logger.info(
            f"Continue-As-New for player {self._state.player_id} "
            f"at {workflow.info().get_current_history_length()} events"
        )

        # Wait for all handlers to complete before continuing.
        # This prevents data loss from in-flight Signal or Update handlers.
        await workflow.wait_condition(workflow.all_handlers_finished)

        # Record session metrics before resetting the counter
        await workflow.execute_activity(
            record_session_metrics,
            args=[
                self._state.player_id,
                self._state.total_actions_count,
                0,  # duration computed from workflow start time in production
            ],
            start_to_close_timeout=timedelta(seconds=30),
            retry_policy=DEFAULT_RETRY_POLICY,
        )

        # Reset session-level counter; keep total lifetime counter
        self._state.session_actions_count = 0

        # Continue-As-New carries the full player state to the new execution
        workflow.continue_as_new(args=[self._state])

    async def _handle_logout(self) -> None:
        """Clean up resources when the player logs out."""
        assert self._state is not None

        # Wait for all handlers to finish processing
        await workflow.wait_condition(workflow.all_handlers_finished)

        # Leave the current room
        if self._state.current_room is not None:
            await workflow.execute_activity(
                leave_game_room,
                args=[
                    self._state.player_id,
                    self._state.current_room.room_id,
                ],
                start_to_close_timeout=timedelta(seconds=30),
                retry_policy=DEFAULT_RETRY_POLICY,
            )
            self._state.current_room = None

        self._state.status = PlayerStatus.OFFLINE
        self._upsert_search_attributes()

        workflow.logger.info(
            f"Player {self._state.player_id} logged out "
            f"after {self._state.total_actions_count} total actions"
        )

    def _increment_action_count(self) -> None:
        """Increment both session and total action counters."""
        self._state.session_actions_count += 1
        self._state.total_actions_count += 1

    def _upsert_search_attributes(self) -> None:
        """Update Search Attributes for operational visibility.

        Search Attributes allow operators to query running Workflows.
        For example: find all players in a specific room, find all
        players above a certain level, or find all players with a
        particular status.
        """
        updates = [
            PLAYER_STATUS_KEY.value_set(self._state.status.value),
            PLAYER_LEVEL_KEY.value_set(self._state.level),
        ]
        if self._state.current_room:
            updates.append(
                CURRENT_ROOM_KEY.value_set(self._state.current_room.room_id)
            )
        workflow.upsert_search_attributes(updates)
# @@@SNIPEND
