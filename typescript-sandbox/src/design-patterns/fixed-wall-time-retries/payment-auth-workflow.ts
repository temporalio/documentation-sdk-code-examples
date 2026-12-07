// @@@SNIPSTART typescript-pattern-fixed-wall-time-retries-sla
import { RetryState } from '@temporalio/common';
import * as wf from '@temporalio/workflow';
import type * as activities from './activities';

const { authorizeTransaction } = wf.proxyActivities<typeof activities>({
  scheduleToCloseTimeout: '2m', // total budget
  startToCloseTimeout: '30s', // per attempt
  retry: {
    initialInterval: '5s',
    backoffCoefficient: 1.5,
    maximumInterval: '30s',
  },
});

export async function paymentAuthWorkflow(transactionId: string): Promise<string> {
  try {
    return await authorizeTransaction(transactionId);
  } catch (err) {
    // TIMEOUT means the budget ran out, whether an attempt was still running or
    // the next retry couldn't start in time. Only the first case has a
    // schedule-to-close TimeoutFailure as its cause.
    if (err instanceof wf.ActivityFailure && err.retryState === RetryState.TIMEOUT) {
      wf.log.error('Authorization failed — 2-minute SLA breached', { transactionId });
    }
    throw err;
  }
}
// @@@SNIPEND
