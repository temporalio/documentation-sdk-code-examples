# @@@SNIPSTART python-pattern-early-return-client
from temporalio.client import (
    Client,
    WithStartWorkflowOperation,
    WorkflowUpdateStage,
)
from temporalio.common import WorkflowIDConflictPolicy

from shared import Transaction, TransactionRequest
from workflow import TransactionWorkflow


async def start_transaction(
    client: Client, tx_request: TransactionRequest, workflow_id: str
) -> Transaction:
    start_op = WithStartWorkflowOperation(
        TransactionWorkflow.run,
        tx_request,
        id=workflow_id,
        task_queue="transactions",
        id_conflict_policy=WorkflowIDConflictPolicy.FAIL,
    )

    update_handle = await client.start_update_with_start_workflow(
        TransactionWorkflow.return_init_result,
        wait_for_stage=WorkflowUpdateStage.COMPLETED,
        start_workflow_operation=start_op,
    )

    # Get initialization result immediately
    tx = await update_handle.result()

    # Use transaction ID immediately while workflow continues
    print(f"Transaction initialized: {tx.id}")
    return tx
# @@@SNIPEND
