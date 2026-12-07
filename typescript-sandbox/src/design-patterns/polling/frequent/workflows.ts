// @@@SNIPSTART typescript-pattern-polling-frequent-workflow
import { proxyActivities } from '@temporalio/workflow';
import type * as activities from './activities';

const { doPoll } = proxyActivities<typeof activities>({
  startToCloseTimeout: '60s',
  heartbeatTimeout: '2s',
});

export async function frequentPollingWorkflow(): Promise<string> {
  return await doPoll();
}
// @@@SNIPEND
