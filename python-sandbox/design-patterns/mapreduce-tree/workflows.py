# @@@SNIPSTART python-pattern-mapreduce-tree-workflow
from datetime import timedelta

from temporalio import workflow
from temporalio.exceptions import ApplicationError
from temporalio.workflow import ParentClosePolicy

with workflow.unsafe.imports_passed_through():
    from activities import process_leaf
    from shared import LEAF_THRESHOLD, MAX_DEPTH, RESULT_SIGNAL, TASK_QUEUE, ResultPayload


@workflow.defn
class LeafWorkflow:
    @workflow.run
    async def run(self, record: str, parent_workflow_id: str) -> None:
        result = await workflow.execute_activity(
            process_leaf,
            record,
            start_to_close_timeout=timedelta(seconds=30),
        )
        parent = workflow.get_external_workflow_handle(parent_workflow_id)
        await parent.signal(RESULT_SIGNAL, ResultPayload(id=record, results=[result]))


@workflow.defn
class NodeWorkflow:
    def __init__(self) -> None:
        self._collected: list[str] = []
        self._received = 0

    @workflow.signal(name=RESULT_SIGNAL)
    def node_result(self, payload: ResultPayload) -> None:
        self._collected.extend(payload.results)
        self._received += 1

    @workflow.run
    async def run(
        self,
        records: list[str],
        depth: int = 0,
        parent_workflow_id: str = "",
    ) -> list[str]:
        if depth > MAX_DEPTH:
            # An ApplicationError fails the Workflow. Other exceptions fail the
            # Workflow Task, which retries without end.
            raise ApplicationError(f"Tree depth exceeded {MAX_DEPTH}", non_retryable=True)

        my_id = workflow.info().workflow_id
        expected = 0

        # A child completes after its Signal reaches this Node, and this Node can close as
        # soon as the last Signal arrives. Abandon children so closing doesn't terminate them.

        if len(records) <= LEAF_THRESHOLD:
            expected = len(records)
            for record in records:
                await workflow.start_child_workflow(
                    LeafWorkflow.run,
                    args=[record, my_id],
                    id=f"{my_id}/leaf-{record}",
                    task_queue=TASK_QUEUE,
                    parent_close_policy=ParentClosePolicy.ABANDON,
                )
        else:
            mid = len(records) // 2
            chunks = [records[:mid], records[mid:]]
            expected = len(chunks)
            for i, chunk in enumerate(chunks):
                await workflow.start_child_workflow(
                    NodeWorkflow.run,
                    args=[chunk, depth + 1, my_id],
                    id=f"{my_id}/node-d{depth+1}-{i}",
                    task_queue=TASK_QUEUE,
                    parent_close_policy=ParentClosePolicy.ABANDON,
                )

        await workflow.wait_condition(lambda: self._received >= expected)

        if parent_workflow_id:
            parent = workflow.get_external_workflow_handle(parent_workflow_id)
            await parent.signal(
                RESULT_SIGNAL, ResultPayload(id=my_id, results=self._collected)
            )

        return self._collected
# @@@SNIPEND
