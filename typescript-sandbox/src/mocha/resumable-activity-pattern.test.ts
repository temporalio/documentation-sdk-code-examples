import { TestWorkflowEnvironment } from '@temporalio/testing';
import { WorkflowHandle } from '@temporalio/client';
import { Worker } from '@temporalio/worker';
import { after, before, beforeEach, describe, it } from 'mocha';
import assert from 'assert';
import * as activities from '../design-patterns/resumable-activity/activities';
import {
  approveSignal,
  getStatusQuery,
  retryWithCorrectionSignal,
  TransferInput,
  transferWorkflow,
} from '../design-patterns/resumable-activity/workflows';

const taskQueue = 'resumable-activity';

describe('Resumable Activity design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;
  let worker: Worker;
  let running: Promise<void>;
  let attemptedAccounts: string[] = [];
  let n = 0;

  before(async () => {
    // The Workflow sets the TransferStatus Search Attribute, so the server must know it.
    testEnv = await TestWorkflowEnvironment.createLocal({
      server: { extraArgs: ['--search-attribute', 'TransferStatus=Keyword'] },
    });
    worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue,
      workflowsPath: require.resolve('../design-patterns/resumable-activity/workflows'),
      activities: {
        async executeTransfer(transfer: TransferInput) {
          attemptedAccounts.push(transfer.toAccount);
          return activities.executeTransfer(transfer);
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

  beforeEach(() => {
    attemptedAccounts = [];
  });

  async function waitForStatus(handle: WorkflowHandle, status: string): Promise<void> {
    const deadline = Date.now() + 10_000;
    while ((await handle.query(getStatusQuery)) !== status) {
      if (Date.now() > deadline) throw new Error(`timed out waiting for ${status}`);
      await new Promise((resolve) => setTimeout(resolve, 100));
    }
  }

  function start() {
    return testEnv.client.workflow.start(transferWorkflow, {
      taskQueue,
      workflowId: `transfer-ts-${++n}`,
      args: [{ fromAccount: 'account-1', toAccount: 'invalid-account', amount: 500 }],
    });
  }

  it('parks for a correction, then completes after approval', async () => {
    const handle = await start();

    await waitForStatus(handle, 'AWAITING_CORRECTION');
    // The error is non-retryable, so the Workflow parked after a single attempt.
    assert.deepEqual(attemptedAccounts, ['invalid-account']);
    const { searchAttributes } = await handle.describe();
    assert.deepEqual(searchAttributes.TransferStatus, ['AWAITING_CORRECTION']);

    await handle.signal(retryWithCorrectionSignal, 'account-123');
    await waitForStatus(handle, 'AWAITING_APPROVAL');
    assert.deepEqual(attemptedAccounts, ['invalid-account', 'account-123']);

    await handle.signal(approveSignal, true);
    assert.equal(await handle.result(), 'Transfer of 500 to account-123 completed');
  });

  it('lets the client reject the corrected transfer', async () => {
    const handle = await start();
    await waitForStatus(handle, 'AWAITING_CORRECTION');
    await handle.signal(retryWithCorrectionSignal, 'account-123');
    await waitForStatus(handle, 'AWAITING_APPROVAL');

    await handle.signal(approveSignal, false);
    assert.equal(await handle.result(), 'Transfer rejected by client');
  });
});
