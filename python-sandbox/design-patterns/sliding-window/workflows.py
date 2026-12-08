# @@@SNIPSTART python-pattern-sliding-window-workflow
from datetime import timedelta

from temporalio import workflow
from temporalio.exceptions import ApplicationError
from temporalio.workflow import ParentClosePolicy

with workflow.unsafe.imports_passed_through():
    from activities import process_record
    from shared import COMPLETION_SIGNAL, TASK_QUEUE, SlidingWindowInput


@workflow.defn
class RecordProcessorWorkflow:
    """Child Workflow: processes one record and signals the parent on completion."""

    @workflow.run
    async def run(self, record_id: str) -> None:
        await workflow.execute_activity(
            process_record,
            record_id,
            start_to_close_timeout=timedelta(seconds=30),
        )
        # Read the parent's Workflow ID from context. It is stable across the parent's
        # continue_as_new runs, so signaling by Workflow ID always reaches the current
        # run. Ignore the not-found error: the parent may have already closed.
        parent = workflow.get_external_workflow_handle(workflow.info().parent.workflow_id)
        try:
            await parent.signal(COMPLETION_SIGNAL, record_id)
        except ApplicationError as e:
            if e.type != "ExternalWorkflowExecutionNotFound":
                raise


@workflow.defn
class SlidingWindowWorkflow:
    """Parent Workflow: maintains a fixed window of concurrent Child Workflows."""

    def __init__(self) -> None:
        # Live in-flight count: +1 per start, -1 per completion signal, carried across
        # runs. An instance field (not a run() local) because the signal handler is a
        # separate method and completions can signal before run() starts.
        self._active = 0
        # Total records completed across all runs, carried over via continue_as_new.
        self._total_processed = 0

    @workflow.signal(name=COMPLETION_SIGNAL)
    def record_completed(self, record_id: str) -> None:
        self._active -= 1
        self._total_processed += 1

    @workflow.run
    async def run(self, input: SlidingWindowInput) -> int:
        # Use += so completions that signal before run() starts are preserved.
        self._total_processed += input.total_processed
        self._active += input.active
        record_ids = input.record_ids
        window_size = input.window_size
        parent_id = workflow.info().workflow_id
        next_index = input.start_index
        # Children started in this run; triggers continue_as_new once it hits window_size.
        dispatched = 0

        # Slide the window: keep it full, starting one child per free slot. The first
        # (window_size - active) slots are already free, so those children start without
        # waiting; after that, each start waits for an in-flight child to free a slot.
        while next_index < len(record_ids):
            # Backpressure: block until the window has a free slot.
            await workflow.wait_condition(lambda: self._active < window_size)
            await workflow.start_child_workflow(
                RecordProcessorWorkflow.run,
                record_ids[next_index],
                id=f"{parent_id}/record-{record_ids[next_index]}",
                task_queue=TASK_QUEUE,
                parent_close_policy=ParentClosePolicy.ABANDON,
            )
            next_index += 1
            dispatched += 1
            self._active += 1

            # Once this run has filled the window with fresh children, continue_as_new so
            # history stays bounded. Carry _active so the next run knows how many children
            # will still signal it.
            if dispatched >= window_size:
                workflow.continue_as_new(
                    SlidingWindowInput(
                        record_ids=record_ids,
                        window_size=window_size,
                        start_index=next_index,
                        total_processed=self._total_processed,
                        active=self._active,
                    )
                )

        # Wait for all remaining in-flight children to complete.
        await workflow.wait_condition(lambda: self._active == 0)
        return self._total_processed
# @@@SNIPEND
