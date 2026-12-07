import { TestWorkflowEnvironment } from '@temporalio/testing';
import { WorkflowFailedError } from '@temporalio/client';
import { ActivityFailure, ApplicationFailure, RetryState } from '@temporalio/common';
import { Worker } from '@temporalio/worker';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import { paymentAuthWorkflow, shortSlaPaymentAuthWorkflow } from '../design-patterns/fixed-wall-time-retries/workflows';

const taskQueue = 'fixed-wall-time-retries';

// A stand-in payment processor that fails a set number of times and counts attempts.
function processor(failures: number) {
  const state = { attempts: 0 };
  return {
    state,
    activities: {
      async authorizeTransaction(transactionId: string) {
        state.attempts++;
        if (state.attempts <= failures) throw ApplicationFailure.retryable('processor unavailable');
        return `Authorized ${transactionId}`;
      },
    },
  };
}

// The server stops when the next retry can't start before the deadline, so the
// cause is the last attempt's error and the retry state records the timeout.
function slaBreached(err: unknown): boolean {
  assert.ok(err instanceof WorkflowFailedError);
  assert.ok(err.cause instanceof ActivityFailure);
  assert.equal(err.cause.retryState, RetryState.TIMEOUT);
  assert.ok(err.cause.cause instanceof ApplicationFailure);
  return true;
}

describe('Fixed Wall-Time Retries design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;
  let n = 0;

  before(async () => {
    testEnv = await TestWorkflowEnvironment.createTimeSkipping();
  });

  after(async () => {
    await testEnv?.teardown();
  });

  async function run(
    workflow: typeof paymentAuthWorkflow | typeof shortSlaPaymentAuthWorkflow,
    p: ReturnType<typeof processor>,
  ): Promise<string> {
    const worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue,
      workflowsPath: require.resolve('../design-patterns/fixed-wall-time-retries/workflows'),
      activities: p.activities,
    });
    return worker.runUntil(
      testEnv.client.workflow.execute(workflow, { taskQueue, workflowId: `auth-ts-${++n}`, args: ['tx-1'] }),
    );
  }

  it('retries until success within the budget', async () => {
    const p = processor(2);
    assert.equal(await run(paymentAuthWorkflow, p), 'Authorized tx-1');
    assert.equal(p.state.attempts, 3);
  });

  it('stops retrying when the two-minute budget runs out', async () => {
    const p = processor(1000);
    await assert.rejects(run(paymentAuthWorkflow, p), slaBreached);
    assert.ok(p.state.attempts > 2 && p.state.attempts < 20, `${p.state.attempts} attempts`);
  });

  it('enforces a short SLA without a per-attempt timeout', async () => {
    const p = processor(1000);
    await assert.rejects(run(shortSlaPaymentAuthWorkflow, p), slaBreached);
    assert.ok(p.state.attempts > 2 && p.state.attempts < 20, `${p.state.attempts} attempts`);
  });
});
