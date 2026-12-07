import { TestWorkflowEnvironment } from '@temporalio/testing';
import { Worker } from '@temporalio/worker';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import { approvalWorkflow, approveSignal } from '../design-patterns/updatable-timer/approval-workflow';
import {
  extendDeadlineSignal,
  multiExtensionApprovalWorkflow,
} from '../design-patterns/updatable-timer/multi-extension-approval-workflow';

const HOUR = 60 * 60 * 1000;
const MINUTE = 60 * 1000;

describe('Updatable Timer design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;

  before(async () => {
    testEnv = await TestWorkflowEnvironment.createTimeSkipping();
  });

  after(async () => {
    await testEnv?.teardown();
  });

  // Both files define an approveSignal, so each file gets its own Worker and Task Queue.
  async function withWorker<T>(file: string, fn: (taskQueue: string) => Promise<T>): Promise<T> {
    const taskQueue = `updatable-timer-${file}`;
    const worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue,
      workflowsPath: require.resolve(`../design-patterns/updatable-timer/${file}`),
    });
    return worker.runUntil(fn(taskQueue));
  }

  it('approves when the Signal arrives before the deadline', async () => {
    await withWorker('approval-workflow', async (taskQueue) => {
      const start = await testEnv.currentTimeMs();
      const handle = await testEnv.client.workflow.start(approvalWorkflow, {
        workflowId: 'approval-ts-approved',
        taskQueue,
        args: [start + HOUR],
      });
      await testEnv.sleep(10 * MINUTE);
      await handle.signal(approveSignal);

      assert.equal(await handle.result(), 'APPROVED');
    });
  });

  it('rejects when the deadline passes without approval', async () => {
    await withWorker('approval-workflow', async (taskQueue) => {
      const start = await testEnv.currentTimeMs();
      const result = await testEnv.client.workflow.execute(approvalWorkflow, {
        workflowId: 'approval-ts-rejected',
        taskQueue,
        args: [start + HOUR],
      });

      assert.equal(result, 'REJECTED');
      assert.ok((await testEnv.currentTimeMs()) - start >= HOUR);
    });
  });

  it('moves the deadline with each extension', async () => {
    await withWorker('multi-extension-approval-workflow', async (taskQueue) => {
      const start = await testEnv.currentTimeMs();
      const handle = await testEnv.client.workflow.start(multiExtensionApprovalWorkflow, {
        workflowId: 'multi-ts-extended',
        taskQueue,
        args: [start + HOUR],
      });
      await testEnv.sleep(30 * MINUTE);
      await handle.signal(extendDeadlineSignal, start + 2 * HOUR);
      await testEnv.sleep(60 * MINUTE);
      await handle.signal(extendDeadlineSignal, start + 3 * HOUR);
      await testEnv.sleep(60 * MINUTE);
      // 2.5 hours in: past both earlier deadlines, but the Workflow is still waiting.
      assert.equal((await handle.describe()).status.name, 'RUNNING');

      assert.equal(await handle.result(), 'REJECTED');
      assert.ok((await testEnv.currentTimeMs()) - start >= 3 * HOUR);
    });
  });

  it('checks approval when the timer expires', async () => {
    await withWorker('multi-extension-approval-workflow', async (taskQueue) => {
      const start = await testEnv.currentTimeMs();
      const handle = await testEnv.client.workflow.start(multiExtensionApprovalWorkflow, {
        workflowId: 'multi-ts-approved',
        taskQueue,
        args: [start + HOUR],
      });
      await testEnv.sleep(10 * MINUTE);
      await handle.signal(approveSignal);

      assert.equal(await handle.result(), 'APPROVED');
      assert.ok((await testEnv.currentTimeMs()) - start >= HOUR, 'the Workflow still waits for the deadline');
    });
  });
});
