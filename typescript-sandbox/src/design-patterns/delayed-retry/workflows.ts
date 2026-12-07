// @@@SNIPSTART typescript-pattern-delayed-retry-workflow
import * as wf from '@temporalio/workflow';
import type * as activities from './activities';

const { callApi } = wf.proxyActivities<typeof activities>({
  startToCloseTimeout: '10s',
  retry: {
    initialInterval: '1s',
    backoffCoefficient: 2,
    maximumAttempts: 10,
  },
});

export async function apiWorkflow(endpoint: string): Promise<string> {
  return await callApi(endpoint);
}
// @@@SNIPEND

export { processWorkflow } from './process-workflow';
