import * as wf from '@temporalio/workflow';
import type * as activities from './activities';

// @@@SNIPSTART typescript-pattern-fixed-wall-time-retries-short-sla
const { authorizeTransaction } = wf.proxyActivities<typeof activities>({
  scheduleToCloseTimeout: '30s',
  retry: {
    initialInterval: '3s',
    backoffCoefficient: 1.5,
  },
});
// @@@SNIPEND

// Authorizes within 30 seconds, with no per-attempt timeout.
export async function shortSlaPaymentAuthWorkflow(transactionId: string): Promise<string> {
  return await authorizeTransaction(transactionId);
}
