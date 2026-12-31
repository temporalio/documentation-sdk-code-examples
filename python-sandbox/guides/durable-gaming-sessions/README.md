# Durable multiplayer game sessions

This sample supports the Temporal guide
[Build durable multiplayer game sessions with the actor model](https://docs.temporal.io/guides/durable-gaming-sessions).
Each file is pulled into the guide with Snipsync.

| File | Guide section |
| --- | --- |
| `models.py` | Phase 1: the data models |
| `activities.py` | Phase 2: the Activities, and Phase 7: the Heartbeating Activity |
| `player_workflow.py` | Phase 3: the player Actor Workflow |
| `worker.py` | Phase 4: the Worker |
| `starter.py` | Phase 5: the client that starts and drives two sessions |

The sample needs temporalio 1.35.0 or later. Earlier releases don't convert the
`str` enums in `models.py` back from JSON, so `process_combat_move` fails on
every attempt.

To run it, start a dev server with the three custom Search Attributes from
Phase 6:

```bash
temporal server start-dev \
  --search-attribute PlayerStatus=Keyword \
  --search-attribute CurrentRoom=Keyword \
  --search-attribute PlayerLevel=Int
```

Then run `uv run worker.py` in one terminal and `uv run starter.py` in another.

Run the tests with `uv run pytest`.
