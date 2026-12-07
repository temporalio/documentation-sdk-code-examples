import {
  condition,
  continueAsNew,
  defineSignal,
  proxyActivities,
  setHandler,
  workflowInfo,
} from '@temporalio/workflow';
import type * as activities from './activities';
import type { OrderItem } from './shared';

const { processItems } = proxyActivities<typeof activities>({
  startToCloseTimeout: '10 seconds',
});

export const addItemSignal = defineSignal<[OrderItem]>('add-item');
export const flushSignal = defineSignal('flush');

// @@@SNIPSTART typescript-pattern-event-accumulator-workflow
export async function accumulatorWorkflow(
  bucketKey: string,
  accumulated: OrderItem[] = [],
  seenKeys: string[] = [],
): Promise<string> {
  const seenSet = new Set(seenKeys);
  const items: OrderItem[] = [...accumulated];
  const unprocessed: OrderItem[] = [];
  let flushRequested = false;

  setHandler(addItemSignal, (item: OrderItem) => {
    unprocessed.push(item);
  });
  setHandler(flushSignal, () => {
    flushRequested = true;
  });

  do {
    // Sliding window: wait for a signal or let the inactivity timer fire
    const timedOut = !(await condition(() => unprocessed.length > 0 || flushRequested, '10 seconds'));

    // Drain and deduplicate incoming signals
    while (unprocessed.length > 0) {
      const item = unprocessed.shift()!;
      if (item.orderId === bucketKey && !seenSet.has(item.itemId)) {
        seenSet.add(item.itemId);
        items.push(item);
      }
    }

    if (timedOut || flushRequested) {
      const result = await processItems(bucketKey, items);
      if (unprocessed.length === 0) return result;
      // More signals arrived after timeout/flush — loop to process them
    }
  } while (unprocessed.length > 0 || !workflowInfo().continueAsNewSuggested);

  // History growing large — continue as new, carrying accumulated state forward
  await continueAsNew<typeof accumulatorWorkflow>(bucketKey, items, [...seenSet]);
  return ''; // unreachable
}
// @@@SNIPEND
