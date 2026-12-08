import { TestWorkflowEnvironment } from '@temporalio/testing';
import { Worker } from '@temporalio/worker';
import { WorkflowFailedError } from '@temporalio/client';
import { ApplicationFailure } from '@temporalio/common';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import { randomUUID } from 'crypto';
import * as activities from '../design-patterns/mapreduce-tree/activities';
import { MAX_DEPTH, TASK_QUEUE } from '../design-patterns/mapreduce-tree/shared';
import { nodeWorkflow } from '../design-patterns/mapreduce-tree/workflows';

describe('MapReduce Tree design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;
  let worker: Worker;
  let running: Promise<void>;

  before(async () => {
    testEnv = await TestWorkflowEnvironment.createLocal();
    worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue: TASK_QUEUE,
      workflowsPath: require.resolve('../design-patterns/mapreduce-tree/workflows'),
      activities,
    });
    running = worker.run();
  });

  after(async () => {
    worker?.shutdown();
    await running;
    await testEnv?.teardown();
  });

  it('splits records into a tree and aggregates every leaf result', async () => {
    const records = Array.from({ length: 20 }, (_, i) => `r${i}`);
    const rootId = `mapreduce-ts-${randomUUID()}`;
    const results = await testEnv.client.workflow.execute(nodeWorkflow, {
      taskQueue: TASK_QUEUE,
      workflowId: rootId,
      args: [records, 0, ''],
    });

    // Every record's result reached the Root, once.
    assert.deepEqual([...results].sort(), records.map((r) => `processed-${r}`).sort());

    // 20 records split into two Nodes of 10, each split again into two of 5. Those
    // are at the threshold, so each starts one Leaf per record. Every child completed.
    const tree: string[] = [];
    for (let i = 0; i < 2; i++) {
      tree.push(`${rootId}/node-d1-${i}`);
      for (let j = 0; j < 2; j++) {
        const node = `${rootId}/node-d1-${i}/node-d2-${j}`;
        tree.push(node);
        for (let n = i * 10 + j * 5; n < i * 10 + j * 5 + 5; n++) tree.push(`${node}/leaf-r${n}`);
      }
    }
    assert.equal(tree.length, 26);
    for (const workflowId of tree) {
      const handle = testEnv.client.workflow.getHandle(workflowId);
      // A child finishes after its Signal reaches the parent, so it can still be running here.
      await handle.result();
      assert.equal((await handle.describe()).status.name, 'COMPLETED', workflowId);
    }
  });

  it('fails the Workflow when the tree is too deep', async () => {
    await assert.rejects(
      testEnv.client.workflow.execute(nodeWorkflow, {
        taskQueue: TASK_QUEUE,
        workflowId: `mapreduce-ts-${randomUUID()}`,
        args: [['r0'], MAX_DEPTH + 1, ''],
        workflowExecutionTimeout: '10 seconds',
      }),
      (err: unknown) =>
        err instanceof WorkflowFailedError &&
        err.cause instanceof ApplicationFailure &&
        err.cause.message === `Tree depth exceeded ${MAX_DEPTH}`,
    );
  });
});
