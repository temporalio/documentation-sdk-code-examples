import { TestWorkflowEnvironment } from '@temporalio/testing';
import { WorkflowHandle } from '@temporalio/client';
import { Worker } from '@temporalio/worker';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import {
  asyncParentWorkflow,
  conditionalParentWorkflow,
  fireAndForgetParentWorkflow,
  parallelParentWorkflow,
  parentWorkflow,
} from '../design-patterns/child-workflows/workflows';

const taskQueue = 'child-workflows-pattern';

// Workflow IDs of the Child Workflows a parent started, read from its Event History.
async function childWorkflowIds(handle: WorkflowHandle): Promise<string[]> {
  const history = await handle.fetchHistory();
  return (history.events ?? [])
    .map((e) => e.childWorkflowExecutionStartedEventAttributes?.workflowExecution?.workflowId)
    .filter((id): id is string => !!id);
}

describe('Child Workflows design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;
  let worker: Worker;
  let running: Promise<void>;

  before(async () => {
    testEnv = await TestWorkflowEnvironment.createLocal();
    worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue,
      workflowsPath: require.resolve('../design-patterns/child-workflows/workflows'),
    });
    running = worker.run();
  });

  after(async () => {
    worker?.shutdown();
    await running;
    await testEnv?.teardown();
  });

  it('waits for a synchronous child and returns its result', async () => {
    const result = await testEnv.client.workflow.execute(parentWorkflow, {
      args: ['order-1'],
      workflowId: 'child-pattern-sync',
      taskQueue,
    });
    assert.equal(result, 'Parent received: processed order-1');
  });

  it('returns the Workflow ID of an asynchronous child, which completes on its own', async () => {
    const childId = await testEnv.client.workflow.execute(asyncParentWorkflow, {
      args: ['order-1'],
      workflowId: 'child-pattern-async',
      taskQueue,
    });
    assert.ok(childId);
    assert.equal(await testEnv.client.workflow.getHandle(childId).result(), 'processed order-1');
  });

  it('runs children in parallel and joins their results in order', async () => {
    const handle = await testEnv.client.workflow.start(parallelParentWorkflow, {
      args: [['a', 'b', 'c']],
      workflowId: 'child-pattern-parallel',
      taskQueue,
    });
    assert.equal(await handle.result(), 'processed a, processed b, processed c');
    assert.equal((await childWorkflowIds(handle)).length, 3);
  });

  it('completes the parent while an abandoned child keeps running', async () => {
    const handle = await testEnv.client.workflow.start(fireAndForgetParentWorkflow, {
      args: ['report'],
      workflowId: 'child-pattern-fire-and-forget',
      taskQueue,
    });
    await handle.result();
    assert.equal((await handle.describe()).status.name, 'COMPLETED');

    const [childId] = await childWorkflowIds(handle);
    const child = testEnv.client.workflow.getHandle(childId);
    assert.equal((await child.describe()).status.name, 'RUNNING');
    await child.terminate('test cleanup');
  });

  for (const [name, order, expected, children] of [
    [
      'skips approval when it is not required',
      { id: 'o-1', requiresApproval: false, amount: 5000 },
      'Order o-1 fulfilled',
      1,
    ],
    ['fulfills an approved order', { id: 'o-2', requiresApproval: true, amount: 500 }, 'Order o-2 fulfilled', 2],
    [
      'rejects an order that approval turns down',
      { id: 'o-3', requiresApproval: true, amount: 5000 },
      'Order rejected',
      1,
    ],
  ] as const) {
    it(`conditional parent ${name}`, async () => {
      const handle = await testEnv.client.workflow.start(conditionalParentWorkflow, {
        args: [order],
        workflowId: `child-pattern-conditional-${order.id}`,
        taskQueue,
      });
      assert.equal(await handle.result(), expected);
      assert.equal((await childWorkflowIds(handle)).length, children);
    });
  }
});
