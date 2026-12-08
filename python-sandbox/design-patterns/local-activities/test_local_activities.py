import uuid
from collections import Counter

from temporalio.api.enums.v1 import EventType
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

from activities import reserve_funds, settle_transaction, validate_transaction
from shared import TASK_QUEUE, Transaction, TransactionRequest
from workflows import TransactionWorkflow


async def test_runs_all_three_activities_in_one_workflow_task():
    async with await WorkflowEnvironment.start_local() as env:
        async with Worker(
            env.client,
            task_queue=TASK_QUEUE,
            workflows=[TransactionWorkflow],
            activities=[validate_transaction, reserve_funds, settle_transaction],
        ):
            handle = await env.client.start_workflow(
                TransactionWorkflow.run,
                TransactionRequest(id="tx-1", amount=100),
                id=f"local-activities-py-{uuid.uuid4()}",
                task_queue=TASK_QUEUE,
            )
            assert await handle.result() == Transaction(id="tx-1", amount=100, status="settled")

            history = await handle.fetch_history()
            events = Counter(e.event_type for e in history.events)
            # Each Local Activity is recorded as a marker, not as Activity Task events.
            assert events[EventType.EVENT_TYPE_MARKER_RECORDED] == 3
            assert events[EventType.EVENT_TYPE_ACTIVITY_TASK_SCHEDULED] == 0
            # All three ran inside a single Workflow Task.
            assert events[EventType.EVENT_TYPE_WORKFLOW_TASK_COMPLETED] == 1
