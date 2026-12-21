# Migrate a Celery task to a Standalone Activity

This sample supports the Temporal guide
[Migrate a Celery task queue to a Temporal Standalone Activity](https://docs.temporal.io/guides/celery-to-standalone-activity).
Each file is pulled into the guide with Snipsync.

| File | Guide step |
| --- | --- |
| `my_activity.py` | Step 4: the Activity that replaces the Celery task |
| `worker.py` | Step 5: the Worker |
| `execute_activity.py` | Step 6: run the Activity and wait for the result |
| `start_activity.py` | Step 7: start the Activity without waiting |
| `execute_activity_with_retry.py` | Step 8: `execute_activity.py` with a Retry Policy |
| `inspect_activities.py` | Step 9: list and count Activities |

To run it, start a dev server with `temporal server start-dev`, then run
`uv run worker.py` in one terminal and the scripts in another.

Run the tests with `uv run pytest`.
