// @@@SNIPSTART typescript-pattern-polling-periodic-child
import { proxyActivities, sleep, continueAsNew } from '@temporalio/workflow';
import type * as activities from './activities';

const { doPoll } = proxyActivities<typeof activities>({
  startToCloseTimeout: '10s',
});

export async function pollingChildWorkflow(pollingIntervalSeconds: number): Promise<string> {
  const maxAttempts = 10;

  for (let i = 0; i < maxAttempts; i++) {
    const result = await doPoll();

    if (result === 'COMPLETED') {
      return result;
    }

    await sleep(`${pollingIntervalSeconds}s`);
  }

  // Continue-as-new to prevent unbounded history
  await continueAsNew<typeof pollingChildWorkflow>(pollingIntervalSeconds);
  return ''; // unreachable
}
// @@@SNIPEND
