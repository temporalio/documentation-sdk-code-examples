import { TestWorkflowEnvironment } from '@temporalio/testing';
import { Worker } from '@temporalio/worker';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import { randomUUID } from 'crypto';
import { setTimeout as sleep } from 'timers/promises';
import { TASK_QUEUE } from '../design-patterns/sliding-window/shared';
import { recordProcessorWorkflow, slidingWindowWorkflow } from '../design-patterns/sliding-window/workflows';

describe('Sliding Window design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;

  before(async () => {
    testEnv = await TestWorkflowEnvironment.createLocal();
  });

  after(async () => {
    await testEnv?.teardown();
  });

  it('keeps at most windowSize children running across Continue-As-New', async () => {
    let inFlight = 0;
    let maxInFlight = 0;
    const processed: string[] = [];
    const worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue: TASK_QUEUE,
      workflowsPath: require.resolve('../design-patterns/sliding-window/workflows'),
      activities: {
        async processRecord(recordId: string) {
          inFlight++;
          maxInFlight = Math.max(maxInFlight, inFlight);
          await sleep(200);
          processed.push(recordId);
          inFlight--;
        },
      },
    });

    const recordIds = Array.from({ length: 10 }, (_, i) => `r${i}`);
    await worker.runUntil(async () => {
      const handle = await testEnv.client.workflow.start(slidingWindowWorkflow, {
        taskQueue: TASK_QUEUE,
        workflowId: `sliding-window-ts-${randomUUID()}`,
        args: [{ recordIds, windowSize: 3 }],
      });
      assert.equal(await handle.result(), 10);

      // The parent continued as new, so the run that returned isn't the first one.
      assert.notEqual((await handle.describe()).runId, handle.firstExecutionRunId);
    });

    // Every record was processed exactly once, never more than the window at a time.
    assert.deepEqual([...processed].sort(), [...recordIds].sort());
    assert.equal(maxInFlight, 3);
  });

  it('lets a child complete when the parent is already closed', async () => {
    let markStarted!: () => void;
    const started = new Promise<void>((resolve) => (markStarted = resolve));
    let release!: () => void;
    const released = new Promise<void>((resolve) => (release = resolve));
    const worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue: TASK_QUEUE,
      workflowsPath: require.resolve('../design-patterns/sliding-window/workflows'),
      activities: {
        async processRecord() {
          markStarted();
          await released;
        },
      },
    });

    await worker.runUntil(async () => {
      const parentId = `sliding-window-ts-${randomUUID()}`;
      const parent = await testEnv.client.workflow.start(slidingWindowWorkflow, {
        taskQueue: TASK_QUEUE,
        workflowId: parentId,
        args: [{ recordIds: ['a'], windowSize: 1 }],
      });
      await started;
      await parent.terminate();
      release();

      // The child's signal finds no open parent, and the child ignores that.
      const child = testEnv.client.workflow.getHandle<typeof recordProcessorWorkflow>(`${parentId}/record-a`);
      await child.result();
    });
  });

  it('counts every completion when children finish quickly', async () => {
    const worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue: TASK_QUEUE,
      workflowsPath: require.resolve('../design-patterns/sliding-window/workflows'),
      activities: { async processRecord() {} },
    });

    await worker.runUntil(async () => {
      // Completion Signals arrive while the parent is starting the next child. The
      // parent must count each one, including any that arrive just before Continue-As-New.
      const total = await testEnv.client.workflow.execute(slidingWindowWorkflow, {
        taskQueue: TASK_QUEUE,
        workflowId: `sliding-window-ts-${randomUUID()}`,
        args: [{ recordIds: Array.from({ length: 30 }, (_, i) => `q${i}`), windowSize: 3 }],
      });
      assert.equal(total, 30);
    });
  });
});
