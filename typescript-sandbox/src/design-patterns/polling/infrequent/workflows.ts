// @@@SNIPSTART typescript-pattern-polling-infrequent-workflow
import { proxyActivities } from '@temporalio/workflow';
import type * as activities from './activities';

const { doPoll } = proxyActivities<typeof activities>({
  startToCloseTimeout: '2s',
  retry: {
    backoffCoefficient: 1,
    initialInterval: '60s',
  },
});

export async function infrequentPollingWorkflow(): Promise<string> {
  return await doPoll();
}
// @@@SNIPEND
