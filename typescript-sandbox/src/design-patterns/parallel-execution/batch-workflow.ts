// @@@SNIPSTART typescript-pattern-parallel-execution-batch
import { proxyActivities } from '@temporalio/workflow';
import type * as activities from './activities';

const { process } = proxyActivities<typeof activities>({
  startToCloseTimeout: '30s',
});

export async function processBatch(items: string[], maxParallel: number): Promise<string[]> {
  const results: string[] = [];

  for (let i = 0; i < items.length; i += maxParallel) {
    const batch = items.slice(i, i + maxParallel);
    const batchResults = await Promise.all(batch.map((item) => process(item)));
    results.push(...batchResults);
  }

  return results;
}
// @@@SNIPEND
