// @@@SNIPSTART typescript-pattern-fast-slow-retries-workflow
import * as wf from '@temporalio/workflow';
import type * as activities from './activities';

const fastDownstream = wf.proxyActivities<typeof activities>({
  startToCloseTimeout: '30s',
  retry: {
    initialInterval: '1s',
    backoffCoefficient: 1.5,
    maximumInterval: '30s',
    maximumAttempts: 10,
  },
});

const slowDownstream = wf.proxyActivities<typeof activities>({
  startToCloseTimeout: '30s',
  retry: {
    initialInterval: '5m',
    backoffCoefficient: 1,
    // maximumAttempts defaults to unlimited
  },
});

export async function fastSlowRetryWorkflow(request: string): Promise<string> {
  // Phase 1: fast retries
  try {
    return await fastDownstream.callDownstream(request);
  } catch (err) {
    // Only an exhausted Activity moves to the slow phase; rethrow anything else, such as cancellation
    if (!(err instanceof wf.ActivityFailure)) throw err;
    wf.log.warn('Fast retries exhausted — switching to slow retry phase', { request });

    // Phase 2: slow retries
    return await slowDownstream.callDownstream(request);
  }
}
// @@@SNIPEND
