import { TestWorkflowEnvironment } from '@temporalio/testing';
import { ActivityFailure, CancelledFailure, WorkflowFailedError } from '@temporalio/client';
import { Context } from '@temporalio/activity';
import { ApplicationFailure } from '@temporalio/common';
import { Worker } from '@temporalio/worker';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import { openAccount } from '../design-patterns/saga/workflows';
import type * as sagaActivities from '../design-patterns/saga/activities';
import type { OpenAccountRequest } from '../design-patterns/saga/shared';

const req: OpenAccountRequest = {
  accountId: 'acct-1',
  address: '1 Main St',
  clientEmail: 'client@example.com',
  bankAccountId: 'bank-1',
};

// Records the order Activities run in. `failOn` names the steps and
// compensations that fail. The step named in `hold` heartbeats until it's
// canceled, and calls `onHold` when it starts.
function recordingActivities(
  calls: string[],
  failOn: string | string[] = [],
  hold?: string,
  onHold?: () => void,
): typeof sagaActivities {
  const failing = Array.isArray(failOn) ? failOn : [failOn];
  const step = (name: string) => async () => {
    calls.push(name);
    if (failing.includes(name)) {
      throw ApplicationFailure.nonRetryable(`${name} failed`);
    }
    if (name === hold) {
      onHold?.();
      for (;;) {
        await Context.current().sleep(100);
        Context.current().heartbeat();
      }
    }
  };
  return {
    createAccount: step('createAccount'),
    addAddress: step('addAddress'),
    addClient: step('addClient'),
    addBankAccount: step('addBankAccount'),
    clearPostalAddresses: step('clearPostalAddresses'),
    removeClient: step('removeClient'),
    disconnectBankAccounts: step('disconnectBankAccounts'),
  };
}

describe('Saga design pattern', () => {
  let testEnv: TestWorkflowEnvironment;

  before(async () => {
    testEnv = await TestWorkflowEnvironment.createLocal();
  });

  after(async () => {
    await testEnv?.teardown();
  });

  async function createWorker(taskQueue: string, activities: typeof sagaActivities) {
    return Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue,
      workflowsPath: require.resolve('../design-patterns/saga/workflows'),
      activities,
    });
  }

  async function run(calls: string[], failOn?: string | string[], workflowId = 'saga-test') {
    const { client } = testEnv;
    const taskQueue = 'saga-test-' + workflowId;
    const worker = await createWorker(taskQueue, recordingActivities(calls, failOn));
    return worker.runUntil(client.workflow.execute(openAccount, { args: [req], workflowId, taskQueue }));
  }

  it('completes when every step succeeds', async () => {
    const calls: string[] = [];
    const result = await run(calls, undefined, 'saga-success');
    assert.equal(result, 'Account acct-1 opened');
    assert.deepEqual(calls, ['createAccount', 'addAddress', 'addClient', 'addBankAccount']);
  });

  it('runs compensations in reverse order and re-throws when the last step fails', async () => {
    const calls: string[] = [];
    await assert.rejects(run(calls, 'addBankAccount', 'saga-fail-last'), WorkflowFailedError);
    assert.deepEqual(calls, [
      'createAccount',
      'addAddress',
      'addClient',
      'addBankAccount',
      'disconnectBankAccounts',
      'removeClient',
      'clearPostalAddresses',
    ]);
  });

  it('runs only the compensations registered before a failed middle step', async () => {
    const calls: string[] = [];
    await assert.rejects(run(calls, 'addClient', 'saga-fail-middle'), WorkflowFailedError);
    assert.deepEqual(calls, ['createAccount', 'addAddress', 'addClient', 'removeClient', 'clearPostalAddresses']);
  });

  it('runs no compensations when the first step fails', async () => {
    const calls: string[] = [];
    await assert.rejects(run(calls, 'createAccount', 'saga-fail-first'), WorkflowFailedError);
    assert.deepEqual(calls, ['createAccount']);
  });

  it('keeps compensating when a compensation fails', async () => {
    const calls: string[] = [];
    await assert.rejects(
      run(calls, ['addBankAccount', 'removeClient'], 'saga-fail-compensation'),
      (err: unknown) =>
        err instanceof WorkflowFailedError &&
        err.cause instanceof ActivityFailure &&
        err.cause.cause?.message === 'addBankAccount failed',
    );
    assert.deepEqual(calls.slice(-3), ['disconnectBankAccounts', 'removeClient', 'clearPostalAddresses']);
  });

  it('runs compensations when the Workflow is canceled', async () => {
    const calls: string[] = [];
    const taskQueue = 'saga-test-canceled';
    let held!: () => void;
    const started = new Promise<void>((resolve) => (held = resolve));
    const worker = await createWorker(taskQueue, recordingActivities(calls, [], 'addBankAccount', () => held()));
    await worker.runUntil(async () => {
      const handle = await testEnv.client.workflow.start(openAccount, {
        args: [req],
        workflowId: 'saga-canceled',
        taskQueue,
      });
      await started;
      await handle.cancel();
      await assert.rejects(
        handle.result(),
        (err: unknown) => err instanceof WorkflowFailedError && err.cause instanceof CancelledFailure,
      );
    });
    assert.deepEqual(calls, [
      'createAccount',
      'addAddress',
      'addClient',
      'addBankAccount',
      'disconnectBankAccounts',
      'removeClient',
      'clearPostalAddresses',
    ]);
  });
});
