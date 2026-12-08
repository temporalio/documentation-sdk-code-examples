// @@@SNIPSTART typescript-pattern-early-return-local-activities-workflow
import { proxyLocalActivities, proxyActivities, defineUpdate, setHandler, condition } from '@temporalio/workflow';
import type * as activities from './activities';
import type { TransactionRequest, Transaction } from './shared';

// Phase 1: local activities — no server round-trips on the hot path.
const { validateTransaction, initTransaction } = proxyLocalActivities<typeof activities>({
  scheduleToCloseTimeout: '5s',
});

// Phase 2: regular activities — background settlement.
const { completeTransaction, cancelTransaction } = proxyActivities<typeof activities>({ startToCloseTimeout: '30s' });

export const getResultUpdate = defineUpdate<Transaction, [TransactionRequest]>('getResult');

export async function transactionWorkflow(req: TransactionRequest): Promise<void> {
  let tx: Transaction | undefined;
  let phase1Done = false;
  let phase1Error: unknown;

  setHandler(getResultUpdate, async () => {
    // The Update handler waits for Phase 1 before returning.
    await condition(() => phase1Done);
    if (phase1Error) throw phase1Error;
    return tx!;
  });

  try {
    // Phase 1: Local Activities run in-process.
    tx = await validateTransaction(req);
    tx = await initTransaction(tx);
  } catch (err) {
    phase1Error = err;
  } finally {
    phase1Done = true;
  }

  if (phase1Error) {
    if (tx !== undefined) {
      await cancelTransaction(tx);
    }
    return;
  }

  // Phase 2: Regular Activity runs in the background.
  await completeTransaction(tx!);
}
// @@@SNIPEND
