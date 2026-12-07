import { TestWorkflowEnvironment } from '@temporalio/testing';
import { WorkflowHandle } from '@temporalio/client';
import { Worker } from '@temporalio/worker';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import * as activities from '../design-patterns/event-accumulator/activities';
import type { OrderItem } from '../design-patterns/event-accumulator/shared';
import { accumulatorWorkflow, addItemSignal, flushSignal } from '../design-patterns/event-accumulator/workflows';

const taskQueue = 'event-accumulator';
const item = (orderId: string, itemId: string): OrderItem => ({ orderId, itemId });

describe('Event Accumulator design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;
  let worker: Worker;
  let running: Promise<void>;
  let batches: OrderItem[][];

  before(async () => {
    testEnv = await TestWorkflowEnvironment.createTimeSkipping();
    worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue,
      workflowsPath: require.resolve('../design-patterns/event-accumulator/workflows'),
      activities: {
        async processItems(bucketKey: string, items: OrderItem[]) {
          batches.push(items);
          return activities.processItems(bucketKey, items);
        },
      },
    });
    running = worker.run();
  });

  after(async () => {
    worker?.shutdown();
    await running;
    await testEnv?.teardown();
  });

  // A producer: Signal-With-Start on the bucket's Workflow ID.
  function send(workflowId: string, bucketKey: string, added: OrderItem): Promise<WorkflowHandle> {
    return testEnv.client.workflow.signalWithStart(accumulatorWorkflow, {
      workflowId,
      taskQueue,
      args: [bucketKey],
      signal: addItemSignal,
      signalArgs: [added],
    });
  }

  async function status(handle: WorkflowHandle): Promise<string> {
    return (await handle.describe()).status.name;
  }

  it('resets the inactivity window on each Signal and drops duplicates', async () => {
    batches = [];
    const handle = await send('accumulator-order-A', 'order-A', item('order-A', 'item-1'));
    await testEnv.sleep('8s');
    await send('accumulator-order-A', 'order-A', item('order-A', 'item-2'));
    await testEnv.sleep('8s');
    await send('accumulator-order-A', 'order-A', item('order-A', 'item-1'));
    await send('accumulator-order-A', 'order-A', item('order-B', 'item-3'));
    await testEnv.sleep('8s');
    // 24 seconds have passed, but never 10 without a Signal.
    assert.equal(await status(handle), 'RUNNING');

    assert.equal(await handle.result(), 'Order order-A: 2 items fulfilled');
    assert.deepEqual(batches, [[item('order-A', 'item-1'), item('order-A', 'item-2')]]);
  });

  it('processes the batch on flush without waiting', async () => {
    batches = [];
    const handle = await send('accumulator-order-flush', 'order-flush', item('order-flush', 'item-1'));
    await handle.signal(flushSignal);

    assert.equal(await handle.result(), 'Order order-flush: 1 items fulfilled');
  });

  it('keeps deduplicating with state carried from the previous run', async () => {
    batches = [];
    const handle = await testEnv.client.workflow.start(accumulatorWorkflow, {
      workflowId: 'accumulator-order-carried',
      taskQueue,
      args: ['order-carried', [item('order-carried', 'item-1')], ['item-1']],
    });
    await handle.signal(addItemSignal, item('order-carried', 'item-1'));
    await handle.signal(addItemSignal, item('order-carried', 'item-2'));

    assert.equal(await handle.result(), 'Order order-carried: 2 items fulfilled');
    assert.deepEqual(batches, [[item('order-carried', 'item-1'), item('order-carried', 'item-2')]]);
  });
});
