# @@@SNIPSTART python-guide-gaming-starter
from __future__ import annotations

import asyncio

from temporalio.client import Client
from temporalio.common import (
    SearchAttributeKey,
    SearchAttributePair,
    TypedSearchAttributes,
)
from temporalio.envconfig import ClientConfig

from models import (
    CombatMoveRequest,
    InventoryItem,
    MoveType,
    PlayerState,
)
from player_workflow import PlayerSessionWorkflow

# Search Attribute keys (must match the Workflow definitions)
PLAYER_STATUS_KEY = SearchAttributeKey.for_keyword("PlayerStatus")
PLAYER_LEVEL_KEY = SearchAttributeKey.for_int("PlayerLevel")


async def start_player_session(
    client: Client, player_id: str, display_name: str
) -> None:
    """Start a new player session Actor Workflow.

    The Workflow Id is derived from the player_id, ensuring that each
    player has exactly one active session. If a session with this
    Workflow Id already exists, this call will raise an error. Use
    the Workflow Id Reuse Policy to control this behavior.
    """
    initial_state = PlayerState(
        player_id=player_id,
        display_name=display_name,
        inventory=[
            InventoryItem(
                item_id="sword-001",
                name="Iron Sword",
                quantity=1,
            ),
            InventoryItem(
                item_id="potion-001",
                name="Health Potion",
                quantity=5,
            ),
        ],
    )

    handle = await client.start_workflow(
        PlayerSessionWorkflow.run,
        initial_state,
        id=f"player-session-{player_id}",
        task_queue="player-session-queue",
        search_attributes=TypedSearchAttributes([
            SearchAttributePair(PLAYER_STATUS_KEY, "online"),
            SearchAttributePair(PLAYER_LEVEL_KEY, 1),
        ]),
    )
    print(f"Started session for {display_name} ({player_id})")
    print(f"  Workflow Id: {handle.id}")


async def join_room(
    client: Client, player_id: str, room_id: str
) -> None:
    """Send a join_room Signal to a player's Actor Workflow."""
    handle = client.get_workflow_handle(
        f"player-session-{player_id}"
    )
    await handle.signal(PlayerSessionWorkflow.join_room, room_id)
    print(f"Player {player_id} sent join_room Signal for {room_id}")


async def attack(
    client: Client,
    player_id: str,
    target_player_id: str,
) -> None:
    """Send a combat move Signal to a player's Actor Workflow."""
    handle = client.get_workflow_handle(
        f"player-session-{player_id}"
    )
    move = CombatMoveRequest(
        move_type=MoveType.ATTACK,
        target_player_id=target_player_id,
    )
    await handle.signal(PlayerSessionWorkflow.execute_move, move)
    print(
        f"Player {player_id} sent attack Signal "
        f"targeting {target_player_id}"
    )


async def check_player_state(
    client: Client, player_id: str
) -> None:
    """Query a player's current state."""
    handle = client.get_workflow_handle(
        f"player-session-{player_id}"
    )
    state = await handle.query(
        PlayerSessionWorkflow.get_player_state
    )
    if state is not None:
        print(f"Player: {state.display_name}")
        print(f"  Status: {state.status.value}")
        print(f"  Health: {state.health}/{state.max_health}")
        print(f"  Level: {state.level}")
        print(f"  Score: {state.score}")
        print(f"  XP: {state.xp}")
        print(
            f"  Room: "
            f"{state.current_room.room_name if state.current_room else 'None'}"
        )
        print(f"  Inventory: {len(state.inventory)} item(s)")
        print(f"  Total actions: {state.total_actions_count}")


async def logout_player(
    client: Client, player_id: str
) -> None:
    """Send a logout Signal to gracefully end a player session."""
    handle = client.get_workflow_handle(
        f"player-session-{player_id}"
    )
    await handle.signal(PlayerSessionWorkflow.logout)
    print(f"Player {player_id} sent logout Signal")


async def main() -> None:
    """Demonstrate a complete player session lifecycle."""
    connect_config = ClientConfig.load_client_connect_config()
    connect_config.setdefault("target_host", "localhost:7233")
    client = await Client.connect(**connect_config)

    # Start two player sessions
    await start_player_session(client, "alice", "Alice the Brave")
    await start_player_session(client, "bob", "Bob the Bold")

    # Give the Workers a moment to pick up the Workflow Tasks
    await asyncio.sleep(2)

    # Alice joins a game room
    await join_room(client, "alice", "dungeon-7")
    await asyncio.sleep(1)

    # Bob joins the same room
    await join_room(client, "bob", "dungeon-7")
    await asyncio.sleep(1)

    # Alice attacks Bob
    await attack(client, "alice", "bob")
    await asyncio.sleep(1)

    # Check Alice's state
    await check_player_state(client, "alice")

    # Logout both players
    await logout_player(client, "alice")
    await logout_player(client, "bob")


if __name__ == "__main__":
    asyncio.run(main())
# @@@SNIPEND
