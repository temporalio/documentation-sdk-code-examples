import { TestWorkflowEnvironment } from '@temporalio/testing';
import { Worker } from '@temporalio/worker';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import { TASK_QUEUE } from '../design-patterns/fanout-child-workflows/shared';
import { fanOutWorkflow, recordBatchWorkflow } from '../design-patterns/fanout-child-workflows/workflows';

describe('Fan-Out Child Workflows design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;

  before(async () => {
    testEnv = await TestWorkflowEnvironment.createLocal();
  });

  after(async () => {
    await testEnv?.teardown();
  });

  it('splits the records into chunks, one child Workflow per chunk', async () => {
    const processed: number[] = [];
    const worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue: TASK_QUEUE,
      workflowsPath: require.resolve('../design-patterns/fanout-child-workflows/workflows'),
      activities: {
        async processRecord(index: number) {
          processed.push(index);
        },
      },
    });

    await worker.runUntil(async () => {
      const total = await testEnv.client.workflow.execute(fanOutWorkflow, {
        taskQueue: TASK_QUEUE,
        workflowId: 'fanout-ts',
        args: [25, 10],
      });
      assert.equal(total, 25);

      // One child per chunk, each with a Workflow ID derived from the parent's and its offset.
      for (const [offset, length] of [
        [0, 10],
        [10, 10],
        [20, 5],
      ]) {
        const child = testEnv.client.workflow.getHandle<typeof recordBatchWorkflow>(`fanout-ts/batch-${offset}`);
        assert.equal(await child.result(), length);
      }
    });

    // Every record was processed exactly once.
    assert.deepEqual(
      [...processed].sort((a, b) => a - b),
      Array.from({ length: 25 }, (_, i) => i),
    );
  });
});
