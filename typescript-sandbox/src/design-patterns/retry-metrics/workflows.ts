// @@@SNIPSTART typescript-pattern-retry-metrics-workflow
import * as wf from '@temporalio/workflow';
import type * as activities from './activities';

const { callDownstreamService } = wf.proxyActivities<typeof activities>({
  startToCloseTimeout: '30s',
  retry: {
    initialInterval: '5s',
    backoffCoefficient: 2,
    maximumInterval: '5m',
    // No maximumAttempts — retries indefinitely until success
  },
});

export async function monitoredRetryWorkflow(endpoint: string): Promise<string> {
  return await callDownstreamService(endpoint);
}
// @@@SNIPEND
