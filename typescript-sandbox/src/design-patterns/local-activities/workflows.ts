// @@@SNIPSTART typescript-pattern-local-activities-workflow
import { proxyLocalActivities } from '@temporalio/workflow';
import type * as activities from './activities';
import type { Transaction, TransactionRequest } from './shared';

const { validateTransaction, reserveFunds, settleTransaction } = proxyLocalActivities<typeof activities>({
  scheduleToCloseTimeout: '10s',
});

export async function transactionWorkflow(req: TransactionRequest): Promise<Transaction> {
  // All three activities run in-process — no server round-trips.
  let tx = await validateTransaction(req);
  tx = await reserveFunds(tx);
  return settleTransaction(tx);
}
// @@@SNIPEND
