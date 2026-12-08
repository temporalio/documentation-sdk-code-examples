// @@@SNIPSTART typescript-pattern-sliding-window-workflow
import {
  ApplicationFailure,
  ParentClosePolicy,
  condition,
  continueAsNew,
  defineSignal,
  getExternalWorkflowHandle,
  proxyActivities,
  setHandler,
  startChild,
  workflowInfo,
} from '@temporalio/workflow';
import type * as activities from './activities';
import { COMPLETION_SIGNAL, TASK_QUEUE, WINDOW_SIZE, type SlidingWindowInput } from './shared';

const { processRecord } = proxyActivities<typeof activities>({
  startToCloseTimeout: '30 seconds',
});

export const completionSignal = defineSignal<[string]>(COMPLETION_SIGNAL);

// Child Workflow: processes one record and signals the parent on completion.
export async function recordProcessorWorkflow(recordId: string): Promise<void> {
  await processRecord(recordId);
  // Read the parent's Workflow ID from context. It is stable across the parent's
  // Continue-as-New runs, so signaling by Workflow ID (no run ID) always reaches
  // the current run. Ignore the not-found error: the parent may have already closed.
  try {
    const parent = getExternalWorkflowHandle(workflowInfo().parent!.workflowId);
    await parent.signal(completionSignal, recordId);
  } catch (err) {
    if (!(err instanceof ApplicationFailure && err.type === 'ExternalWorkflowExecutionNotFound')) throw err;
  }
}

// Parent Workflow: maintains a fixed window of concurrent Child Workflows and calls
// Continue-as-New after dispatching windowSize children so history stays bounded.
export async function slidingWindowWorkflow(input: SlidingWindowInput): Promise<number> {
  const { recordIds, windowSize = WINDOW_SIZE, startIndex = 0 } = input;
  const parentId = workflowInfo().workflowId;
  // Total records completed across all runs, carried over via Continue-as-New.
  let totalProcessed = input.totalProcessed ?? 0;
  // Children started in this run; triggers Continue-as-New once it hits windowSize.
  let dispatched = 0;
  // Live in-flight count: +1 per start, -1 per completion signal, carried across runs.
  let active = input.active ?? 0;

  setHandler(completionSignal, () => {
    active--;
    totalProcessed++;
  });

  // Slide the window: keep it full, starting one child per free slot. The first
  // (windowSize - active) slots are already free, so those children start without
  // waiting; after that, each start waits for an in-flight child to free a slot.
  let nextIndex = startIndex;
  while (nextIndex < recordIds.length) {
    // Backpressure: block until the window has a free slot.
    await condition(() => active < windowSize);
    await startChild(recordProcessorWorkflow, {
      args: [recordIds[nextIndex]],
      workflowId: `${parentId}/record-${recordIds[nextIndex]}`,
      taskQueue: TASK_QUEUE,
      parentClosePolicy: ParentClosePolicy.ABANDON,
    });
    nextIndex++;
    dispatched++;
    active++;

    // Once this run has filled the window with fresh children, Continue-as-New so
    // history stays bounded. Carry active so the next run knows how many children
    // will still signal it.
    if (dispatched >= windowSize) {
      await continueAsNew<typeof slidingWindowWorkflow>({
        recordIds,
        windowSize,
        startIndex: nextIndex,
        totalProcessed,
        active,
      });
    }
  }

  // Wait for all remaining in-flight children to complete.
  await condition(() => active === 0);
  return totalProcessed;
}
// @@@SNIPEND
