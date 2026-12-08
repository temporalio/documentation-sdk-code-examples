import { proxyLocalActivities } from '@temporalio/workflow';
import type * as activities from './activities';
import type { Transaction, TransactionRequest } from './shared';

// Local Activities keep the whole Workflow in one Workflow Task.
const { validateTransaction, settleTransaction } = proxyLocalActivities<typeof activities>({
  scheduleToCloseTimeout: '5s',
});

export async function transactionWorkflow(req: TransactionRequest): Promise<Transaction> {
  const tx = await validateTransaction(req);
  return settleTransaction(tx);
}
