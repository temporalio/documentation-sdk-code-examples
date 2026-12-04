// @@@SNIPSTART typescript-pattern-parallel-execution-basic
import { proxyActivities } from '@temporalio/workflow';
import type * as activities from './activities';

const { process } = proxyActivities<typeof activities>({
  startToCloseTimeout: '30s',
});

export async function processInParallel(items: string[]): Promise<string[]> {
  const promises = items.map((item) => process(item));
  return await Promise.all(promises);
}
// @@@SNIPEND
