"""A stand-in for the external job system in Pattern 3. It keeps each job's
task token so the callback handler can find it, as a database row would."""

import itertools

_ids = itertools.count(1)
task_tokens: dict[str, str] = {}


async def submit(payload: str, callback_url: str, task_token_hex: str) -> str:
    job_id = f"job-{next(_ids)}"
    task_tokens[job_id] = task_token_hex
    return job_id
