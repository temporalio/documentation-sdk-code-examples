import { TestWorkflowEnvironment } from '@temporalio/testing';
import { WorkflowFailedError } from '@temporalio/client';
import { ActivityFailure, ApplicationFailure, RetryState } from '@temporalio/common';
import { Worker } from '@temporalio/worker';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import { paymentWorkflow, welcomeWorkflow } from '../design-patterns/fixed-count-retries/workflows';

const taskQueue = 'fixed-count-retries';

// Stand-ins for the Activities that fail a set number of times and count attempts.
function api(failures: number) {
  const state = { attempts: 0 };
  const call = (result: string) => {
    state.attempts++;
    if (state.attempts <= failures) throw ApplicationFailure.retryable('API unavailable');
    return result;
  };
  return {
    state,
    activities: {
      async chargePaymentApi(orderId: string) {
        return call(`Charged order ${orderId}`);
      },
      async sendWelcomeEmail(userId: string) {
        return call(`Welcome email sent to ${userId}`);
      },
    },
  };
}

describe('Fixed Count of Retries design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;
  let n = 0;

  before(async () => {
    testEnv = await TestWorkflowEnvironment.createTimeSkipping();
  });

  after(async () => {
    await testEnv?.teardown();
  });

  async function run<T>(fn: (taskQueue: string, workflowId: string) => Promise<T>, a: ReturnType<typeof api>) {
    const worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue,
      workflowsPath: require.resolve('../design-patterns/fixed-count-retries/workflows'),
      activities: a.activities,
    });
    return worker.runUntil(fn(taskQueue, `retries-ts-${++n}`));
  }

  it('succeeds within the cap', async () => {
    const a = api(2);
    const result = await run(
      (taskQueue, workflowId) =>
        testEnv.client.workflow.execute(paymentWorkflow, { taskQueue, workflowId, args: ['o-1'] }),
      a,
    );
    assert.equal(result, 'Charged order o-1');
    assert.equal(a.state.attempts, 3);
  });

  it('stops after three attempts', async () => {
    const a = api(100);
    await run(
      (taskQueue, workflowId) =>
        assert.rejects(
          testEnv.client.workflow.execute(paymentWorkflow, { taskQueue, workflowId, args: ['o-2'] }),
          (err: unknown) => {
            assert.ok(err instanceof WorkflowFailedError);
            assert.ok(err.cause instanceof ActivityFailure);
            assert.equal(err.cause.retryState, RetryState.MAXIMUM_ATTEMPTS_REACHED);
            return true;
          },
        ),
      a,
    );
    assert.equal(a.state.attempts, 3);
  });

  it('does not retry the welcome email', async () => {
    const a = api(1);
    await run(
      (taskQueue, workflowId) =>
        assert.rejects(
          testEnv.client.workflow.execute(welcomeWorkflow, { taskQueue, workflowId, args: ['user-1'] }),
          WorkflowFailedError,
        ),
      a,
    );
    assert.equal(a.state.attempts, 1);
  });
});
