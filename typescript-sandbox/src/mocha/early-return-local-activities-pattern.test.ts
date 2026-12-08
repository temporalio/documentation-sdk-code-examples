import { TestWorkflowEnvironment } from '@temporalio/testing';
import { Worker } from '@temporalio/worker';
import { WithStartWorkflowOperation, WorkflowUpdateFailedError } from '@temporalio/client';
import { temporal } from '@temporalio/proto';
import { after, before, beforeEach, describe, it } from 'mocha';
import assert from 'assert';
import { randomUUID } from 'crypto';
import * as activities from '../design-patterns/early-return-local-activities/activities';
import { TASK_QUEUE, Transaction, TransactionRequest } from '../design-patterns/early-return-local-activities/shared';
import { getResultUpdate, transactionWorkflow } from '../design-patterns/early-return-local-activities/workflows';

const { EventType } = temporal.api.enums.v1;

describe('Early Return with Local Activities design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;
  let calls: string[] = [];

  before(async () => {
    testEnv = await TestWorkflowEnvironment.createLocal();
  });

  after(async () => {
    await testEnv?.teardown();
  });

  beforeEach(() => {
    calls = [];
  });

  function createWorker() {
    return Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue: TASK_QUEUE,
      workflowsPath: require.resolve('../design-patterns/early-return-local-activities/workflows'),
      activities: {
        ...activities,
        async completeTransaction(tx: Transaction) {
          calls.push('complete');
          await activities.completeTransaction(tx);
        },
        async cancelTransaction(tx: Transaction) {
          calls.push(`cancel ${tx.status}`);
        },
      },
    });
  }

  async function startTransaction(req: TransactionRequest, workflowId: string) {
    const startWorkflowOperation = new WithStartWorkflowOperation(transactionWorkflow, {
      workflowId,
      args: [req],
      taskQueue: TASK_QUEUE,
      workflowIdConflictPolicy: 'FAIL',
    });
    const tx = await testEnv.client.workflow.executeUpdateWithStart(getResultUpdate, {
      args: [req],
      startWorkflowOperation,
    });
    return { tx, handle: await startWorkflowOperation.workflowHandle() };
  }

  it('returns after Phase 1 while Phase 2 runs', async () => {
    const worker = await createWorker();
    await worker.runUntil(async () => {
      const { tx, handle } = await startTransaction({ amount: 10, currency: 'USD' }, `tx-ts-${randomUUID()}`);
      assert.ok(tx.id.startsWith('tx-'));
      assert.equal(tx.status, 'INITIALIZED');
      // Settlement is still running when the caller gets the transaction.
      assert.equal((await handle.describe()).status.name, 'RUNNING');
      await handle.result();
      assert.deepEqual(calls, ['complete']);

      const events = ((await handle.fetchHistory()).events ?? []).map((e) => e.eventType);
      const updateCompleted = events.indexOf(EventType.EVENT_TYPE_WORKFLOW_EXECUTION_UPDATE_COMPLETED);
      // Both Phase 1 Local Activities ran, as markers, in the first Workflow Task. That
      // task also scheduled Phase 2 and completed the Update, before Phase 2 finished.
      assert.equal(events.filter((e) => e === EventType.EVENT_TYPE_MARKER_RECORDED).length, 2);
      assert.equal(
        events.slice(0, updateCompleted).filter((e) => e === EventType.EVENT_TYPE_WORKFLOW_TASK_COMPLETED).length,
        1,
      );
      assert.ok(updateCompleted < events.indexOf(EventType.EVENT_TYPE_ACTIVITY_TASK_COMPLETED));
    });
  });

  it('fails the Update without compensation when validation fails', async () => {
    const worker = await createWorker();
    await worker.runUntil(async () => {
      const workflowId = `tx-ts-${randomUUID()}`;
      await assert.rejects(
        startTransaction({ amount: 0, currency: 'USD' }, workflowId),
        (err: unknown) => err instanceof WorkflowUpdateFailedError && /invalid amount/.test(String(err.cause?.message)),
      );
      await testEnv.client.workflow.getHandle(workflowId).result();
    });
    // There was no transaction to cancel.
    assert.deepEqual(calls, []);
  });

  it('fails the Update and cancels when initialization fails', async () => {
    const worker = await createWorker();
    await worker.runUntil(async () => {
      const workflowId = `tx-ts-${randomUUID()}`;
      await assert.rejects(
        startTransaction({ amount: 10, currency: 'XYZ' }, workflowId),
        (err: unknown) =>
          err instanceof WorkflowUpdateFailedError && /no ledger for currency XYZ/.test(String(err.cause?.message)),
      );
      await testEnv.client.workflow.getHandle(workflowId).result();
    });
    // The validated transaction is cancelled instead of settled.
    assert.deepEqual(calls, ['cancel VALIDATED']);
  });
});
