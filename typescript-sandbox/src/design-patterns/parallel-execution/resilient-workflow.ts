// @@@SNIPSTART typescript-pattern-parallel-execution-error-handling
import { proxyActivities } from '@temporalio/workflow';
import type * as activities from './activities';

const { process } = proxyActivities<typeof activities>({
  startToCloseTimeout: '30s',
});

export interface Result {
  item: string;
  output?: string;
  error?: string;
}

export async function processWithErrorHandling(items: string[]): Promise<Result[]> {
  const settled = await Promise.allSettled(items.map((item) => process(item)));

  return settled.map((outcome, i) => {
    if (outcome.status === 'fulfilled') {
      return { item: items[i], output: outcome.value };
    }
    return { item: items[i], error: String(outcome.reason) };
  });
}
// @@@SNIPEND
