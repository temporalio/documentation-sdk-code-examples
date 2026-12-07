import { TestWorkflowEnvironment } from '@temporalio/testing';
import { Context } from '@temporalio/activity';
import { ApplicationFailure } from '@temporalio/common';
import { Worker } from '@temporalio/worker';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import { fastSlowRetryWorkflow } from '../design-patterns/fast-slow-retries/workflows';

describe('Fast/Slow Retries design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;
  let n = 0;

  before(async () => {
    testEnv = await TestWorkflowEnvironment.createTimeSkipping();
  });

  after(async () => {
    await testEnv?.teardown();
  });

  // Runs the Workflow against a downstream stand-in that fails a set number of times,
  // and returns the result and each call's attempt number.
  async function run(failures: number): Promise<[string, number[]]> {
    let calls = 0;
    const attempts: number[] = [];
    const worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue: 'fast-slow-retries',
      workflowsPath: require.resolve('../design-patterns/fast-slow-retries/workflows'),
      activities: {
        async callDownstream(request: string) {
          calls++;
          attempts.push(Context.current().info.attempt);
          if (calls <= failures) throw ApplicationFailure.retryable('downstream unavailable');
          return `Handled ${request}`;
        },
      },
    });
    const result = await worker.runUntil(
      testEnv.client.workflow.execute(fastSlowRetryWorkflow, {
        taskQueue: 'fast-slow-retries',
        workflowId: `retry-ts-${++n}`,
        args: ['req-1'],
      }),
    );
    return [result, attempts];
  }

  it('recovers from transient errors in the fast phase', async () => {
    const [result, attempts] = await run(3);
    assert.equal(result, 'Handled req-1');
    assert.deepEqual(attempts, [1, 2, 3, 4]);
  });

  it('switches to slow retries when the fast phase is exhausted', async () => {
    const [result, attempts] = await run(12);
    assert.equal(result, 'Handled req-1');
    // Ten fast attempts, then a new Activity whose third attempt succeeds.
    assert.deepEqual(attempts, [1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 1, 2, 3]);
  });
});
