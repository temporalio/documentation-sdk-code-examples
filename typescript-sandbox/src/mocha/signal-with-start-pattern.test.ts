import { TestWorkflowEnvironment } from '@temporalio/testing';
import { Worker } from '@temporalio/worker';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import { addItem } from '../design-patterns/signal-with-start/client';
import { itemsQuery } from '../design-patterns/signal-with-start/workflows';

describe('Signal with Start design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;
  let worker: Worker;
  let running: Promise<void>;

  before(async () => {
    testEnv = await TestWorkflowEnvironment.createLocal();
    worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue: 'carts',
      workflowsPath: require.resolve('../design-patterns/signal-with-start/workflows'),
    });
    running = worker.run();
  });

  after(async () => {
    worker?.shutdown();
    await running;
    await testEnv?.teardown();
  });

  it('starts the cart on the first item and signals the same run after that', async () => {
    await addItem(testEnv.client, 'ts-1', 'item-1', 'apple', 2);
    const handle = testEnv.client.workflow.getHandle('cart-ts-1');
    const firstRun = (await handle.describe()).runId;

    await addItem(testEnv.client, 'ts-1', 'item-2', 'pear', 1);

    assert.equal((await handle.describe()).runId, firstRun);
    assert.deepEqual(await handle.query(itemsQuery), [
      { productId: 'apple', quantity: 2 },
      { productId: 'pear', quantity: 1 },
    ]);
  });

  it('ignores a duplicate item ID', async () => {
    await addItem(testEnv.client, 'ts-2', 'item-1', 'apple', 2);
    await addItem(testEnv.client, 'ts-2', 'item-1', 'apple', 2);

    const handle = testEnv.client.workflow.getHandle('cart-ts-2');
    assert.deepEqual(await handle.query(itemsQuery), [{ productId: 'apple', quantity: 2 }]);
  });
});
