import * as wf from '@temporalio/workflow';
import type * as backoffActivities from './backoff-activities';

const { process } = wf.proxyActivities<typeof backoffActivities>({
  startToCloseTimeout: '10s',
  retry: {
    initialInterval: '1s',
    backoffCoefficient: 2,
    maximumAttempts: 10,
  },
});

// Runs process with the same RetryPolicy as apiWorkflow.
export async function processWorkflow(input: string): Promise<string> {
  return await process(input);
}
