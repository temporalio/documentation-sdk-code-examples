import { TestWorkflowEnvironment } from '@temporalio/testing';
import { WorkflowFailedError } from '@temporalio/client';
import { ApplicationFailure, CancelledFailure } from '@temporalio/common';
import { Worker } from '@temporalio/worker';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import * as activities from '../design-patterns/pick-first/activities';
import { pickFirstWithCleanup, pickFirstWorkflow } from '../design-patterns/pick-first/workflows';

// The winner branch returns at once. Every other branch runs the real
// sampleActivity, and the branches that handle cancellation are recorded.
function race(winner: string, winnerError?: Error) {
  const cancelled: string[] = [];
  async function sampleActivity(branchID: string): Promise<string> {
    if (branchID === winner) {
      if (winnerError) throw winnerError;
      return `Branch ${branchID} completed`;
    }
    try {
      return await activities.sampleActivity(branchID);
    } catch (err) {
      if (err instanceof CancelledFailure) cancelled.push(branchID);
      throw err;
    }
  }
  return { activities: { sampleActivity }, cancelled };
}

async function waitFor(condition: () => boolean, timeoutMs = 15_000): Promise<void> {
  const deadline = Date.now() + timeoutMs;
  while (!condition()) {
    if (Date.now() > deadline) throw new Error('timed out waiting for condition');
    await new Promise((resolve) => setTimeout(resolve, 100));
  }
}

describe('Pick First design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;

  before(async () => {
    testEnv = await TestWorkflowEnvironment.createLocal();
  });

  after(async () => {
    await testEnv?.teardown();
  });

  // Runs fn with a Worker that uses the given race Activity. Each test gets its own Task Queue.
  async function withWorker<T>(name: string, r: ReturnType<typeof race>, fn: (taskQueue: string) => Promise<T>) {
    const taskQueue = `pick-first-${name}`;
    const worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue,
      workflowsPath: require.resolve('../design-patterns/pick-first/workflows'),
      activities: r.activities,
    });
    return worker.runUntil(fn(taskQueue));
  }

  it('returns the first result and cancels the other Activity', async () => {
    const r = race('option1');
    await withWorker('basic', r, async (taskQueue) => {
      const result = await testEnv.client.workflow.execute(pickFirstWorkflow, {
        workflowId: 'pick-first-basic',
        taskQueue,
      });
      assert.equal(result, 'Branch option1 completed');
      // The Workflow doesn't wait, so option2 sees its cancellation after the Workflow completes.
      await waitFor(() => r.cancelled.length === 1);
    });
    assert.deepEqual(r.cancelled, ['option2']);
  });

  it("fails with the winner's error", async () => {
    const r = race('option2', ApplicationFailure.nonRetryable('option2 failed'));
    await withWorker('error', r, (taskQueue) =>
      assert.rejects(
        testEnv.client.workflow.execute(pickFirstWorkflow, { workflowId: 'pick-first-error', taskQueue }),
        WorkflowFailedError,
      ),
    );
  });

  it('waits for the cancelled Activity to finish before returning', async () => {
    const r = race('branch2');
    const result = await withWorker('cleanup', r, (taskQueue) =>
      testEnv.client.workflow.execute(pickFirstWithCleanup, { workflowId: 'pick-first-cleanup', taskQueue }),
    );
    assert.equal(result, 'Branch branch2 completed');
    assert.deepEqual(r.cancelled, ['branch1']);
  });
});
