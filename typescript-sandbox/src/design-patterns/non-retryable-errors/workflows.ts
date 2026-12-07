import * as wf from '@temporalio/workflow';
import type * as activities from './activities';

// @@@SNIPSTART typescript-pattern-non-retryable-errors-policy-workflow
const { processOrder } = wf.proxyActivities<typeof activities>({
  startToCloseTimeout: '10s',
  retry: {
    nonRetryableErrorTypes: ['OrderNotFoundError', 'ValidationError'],
  },
});
// @@@SNIPEND

export async function orderWorkflow(orderId: string): Promise<string> {
  // @@@SNIPSTART typescript-pattern-non-retryable-errors-handling
  try {
    return await processOrder(orderId);
  } catch (err) {
    if (err instanceof wf.ActivityFailure && err.cause instanceof wf.ApplicationFailure) {
      if (err.cause.type === 'ValidationError') {
        return `Order rejected: ${err.cause.message}`;
      }
      if (err.cause.type === 'OrderNotFoundError') {
        return `Order not found: ${err.cause.message}`;
      }
    }
    throw err;
  }
  // @@@SNIPEND
}
