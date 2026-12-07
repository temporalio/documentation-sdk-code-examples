// @@@SNIPSTART typescript-pattern-early-return-client
import { Client, WithStartWorkflowOperation, WorkflowHandle } from '@temporalio/client';
import type { Transaction, TransactionRequest } from './shared';
import { returnInitResultUpdate, transactionWorkflow } from './workflows';

export async function startTransaction(
  client: Client,
  txRequest: TransactionRequest,
  workflowId: string,
): Promise<[Transaction, WorkflowHandle<typeof transactionWorkflow>]> {
  const startWorkflowOperation = new WithStartWorkflowOperation(transactionWorkflow, {
    workflowId,
    args: [txRequest],
    taskQueue: 'transactions',
    workflowIdConflictPolicy: 'FAIL',
  });

  const tx = await client.workflow.executeUpdateWithStart(returnInitResultUpdate, { startWorkflowOperation });

  const wfHandle = await startWorkflowOperation.workflowHandle();

  // Use transaction ID immediately while workflow continues
  console.log(`Transaction initialized: ${tx.id}`);

  // Optionally wait for the workflow to complete with wfHandle.result()
  return [tx, wfHandle];
}
// @@@SNIPEND
