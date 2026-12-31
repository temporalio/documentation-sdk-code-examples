# @@@SNIPSTART python-guide-gaming-models
from __future__ import annotations

import enum
from dataclasses import dataclass, field


class PlayerStatus(str, enum.Enum):
    """Represents the current lifecycle state of a player session."""

    ONLINE = "online"
    IN_ROOM = "in_room"
    IN_COMBAT = "in_combat"
    IDLE = "idle"
    OFFLINE = "offline"


class MoveType(str, enum.Enum):
    """Types of combat moves a player can execute."""

    ATTACK = "attack"
    DEFEND = "defend"
    HEAL = "heal"
    SPECIAL = "special"


@dataclass
class InventoryItem:
    """A single item in a player's inventory."""

    item_id: str
    name: str
    quantity: int = 1


@dataclass
class CombatMoveRequest:
    """A request from a player to execute a combat move."""

    move_type: MoveType
    target_player_id: str | None = None
    event_id: str = ""  # Idempotency key; callers should always provide one


@dataclass
class CombatMoveResult:
    """The outcome of a combat move."""

    damage_dealt: int = 0
    damage_received: int = 0
    xp_earned: int = 0
    move_description: str = ""


@dataclass
class LeaderboardEntry:
    """A player's leaderboard record."""

    player_id: str
    score: int
    rank: int = 0


@dataclass
class RoomInfo:
    """Information about a game room the player has joined."""

    room_id: str
    room_name: str
    player_count: int = 0
    max_players: int = 20


@dataclass
class PlayerState:
    """The complete state of a player session.

    This dataclass is the state that the Actor Workflow carries through
    Continue-As-New cycles. It contains everything needed to reconstruct
    the player's session context.
    """

    player_id: str
    display_name: str
    status: PlayerStatus = PlayerStatus.ONLINE
    current_room: RoomInfo | None = None
    inventory: list[InventoryItem] = field(default_factory=list)
    health: int = 100
    max_health: int = 100
    xp: int = 0
    level: int = 1
    score: int = 0
    session_actions_count: int = 0
    total_actions_count: int = 0
    pending_notifications: list[str] = field(default_factory=list)
# @@@SNIPEND
