// @@@SNIPSTART typescript-pattern-resumable-activity-workflow
import * as wf from '@temporalio/workflow';
import type * as activities from './activities';

export interface TransferInput {
  fromAccount: string;
  toAccount: string;
  amount: number;
}

export const retryWithCorrectionSignal = wf.defineSignal<[string]>('retryWithCorrection');
export const approveSignal = wf.defineSignal<[boolean]>('approve');
export const getStatusQuery = wf.defineQuery<string>('getStatus');

const { executeTransfer } = wf.proxyActivities<typeof activities>({
  startToCloseTimeout: '30s',
  retry: { maximumAttempts: 3 },
});

export async function transferWorkflow(input: TransferInput): Promise<string> {
  let status = 'PENDING';
  let correctedAccount: string | undefined;
  let approval: boolean | undefined;

  wf.setHandler(retryWithCorrectionSignal, (account: string) => {
    correctedAccount = account;
  });
  wf.setHandler(approveSignal, (decision: boolean) => {
    approval = decision;
  });
  wf.setHandler(getStatusQuery, () => status);

  let account = input.toAccount;
  let correctionCount = 0;

  while (true) {
    status = 'TRANSFERRING';
    try {
      await executeTransfer({ ...input, toAccount: account });
      break; // Activity succeeded — exit the correction loop
    } catch (err) {
      correctionCount++;
      if (correctionCount > 5) {
        status = 'FAILED';
        wf.upsertSearchAttributes({ TransferStatus: [status] });
        throw err;
      }
      status = 'AWAITING_CORRECTION';
      wf.upsertSearchAttributes({ TransferStatus: [status] });
      wf.log.warn('Transfer failed — waiting for account correction', { account });
      // Park until the admin sends a correction signal
      await wf.condition(() => correctedAccount !== undefined);
      account = correctedAccount!;
      correctedAccount = undefined;
    }
  }

  status = 'AWAITING_APPROVAL';
  await wf.condition(() => approval !== undefined);

  if (approval) {
    status = 'COMPLETED';
    return `Transfer of ${input.amount} to ${account} completed`;
  }
  status = 'REJECTED';
  return 'Transfer rejected by client';
}
// @@@SNIPEND
