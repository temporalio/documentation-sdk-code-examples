// @@@SNIPSTART typescript-pattern-early-return-workflow
import { defineUpdate, setHandler, condition, proxyActivities, proxyLocalActivities } from '@temporalio/workflow';
import type * as activities from './activities';
import type { Transaction, TransactionRequest } from './shared';

const { initTransaction } = proxyLocalActivities<typeof activities>({
  scheduleToCloseTimeout: '5s',
});

// Phase 2 runs as regular Activities. A Local Activity runs inside the Workflow Task,
// which would hold back the Update result until the slow step finished.
const { completeTransaction, cancelTransaction } = proxyActivities<typeof activities>({
  startToCloseTimeout: '30s',
});

export const returnInitResultUpdate = defineUpdate<Transaction>('returnInitResult');

export async function transactionWorkflow(txRequest: TransactionRequest): Promise<Transaction> {
  let tx: Transaction | undefined;
  let initDone = false;
  let initError: Error | undefined;

  // Register update handler that waits for initialization
  setHandler(returnInitResultUpdate, async () => {
    await condition(() => initDone);
    if (initError) {
      throw initError;
    }
    return tx!;
  });

  // Phase 1: Fast synchronous initialization (local activity)
  try {
    tx = await initTransaction(txRequest);
  } catch (err) {
    initError = err as Error;
  } finally {
    initDone = true; // Signal update handler
  }

  // Phase 2: Slow asynchronous completion
  if (initError) {
    await cancelTransaction(tx);
    throw initError;
  }

  await completeTransaction(tx!);
  return tx!;
}
// @@@SNIPEND
