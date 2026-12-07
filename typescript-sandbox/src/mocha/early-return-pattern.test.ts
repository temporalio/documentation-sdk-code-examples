import { TestWorkflowEnvironment } from '@temporalio/testing';
import { WorkflowFailedError, WorkflowUpdateFailedError } from '@temporalio/client';
import { Worker } from '@temporalio/worker';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import * as activities from '../design-patterns/early-return/activities';
import { startTransaction } from '../design-patterns/early-return/client';

describe('Early Return design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;
  let worker: Worker;
  let running: Promise<void>;
  const calls: string[] = [];

  before(async () => {
    testEnv = await TestWorkflowEnvironment.createLocal();
    worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue: 'transactions',
      workflowsPath: require.resolve('../design-patterns/early-return/workflows'),
      activities: {
        initTransaction: activities.initTransaction,
        async completeTransaction(tx: Parameters<typeof activities.completeTransaction>[0]) {
          calls.push('complete');
          await activities.completeTransaction(tx);
        },
        async cancelTransaction() {
          calls.push('cancel');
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

  it('returns the transaction before the Workflow completes', async () => {
    calls.length = 0;
    const [tx, handle] = await startTransaction(testEnv.client, { amount: 10, currency: 'USD' }, 'transaction-ts-1');

    assert.match(tx.id, /^tx-/);
    assert.equal(tx.status, 'INITIALIZED');
    // The completion step is still running when the caller gets the transaction.
    assert.equal((await handle.describe()).status.name, 'RUNNING');
    assert.deepEqual(await handle.result(), tx);
    assert.deepEqual(calls, ['complete']);
  });

  it('fails the Update and cancels when initialization fails', async () => {
    calls.length = 0;
    await assert.rejects(
      startTransaction(testEnv.client, { amount: 0, currency: 'USD' }, 'transaction-ts-2'),
      (err: unknown) => {
        assert.ok(err instanceof WorkflowUpdateFailedError, String(err));
        assert.match(String(err.cause), /invalid amount/);
        return true;
      },
    );
    await assert.rejects(testEnv.client.workflow.getHandle('transaction-ts-2').result(), WorkflowFailedError);
    assert.deepEqual(calls, ['cancel']);
  });
});
