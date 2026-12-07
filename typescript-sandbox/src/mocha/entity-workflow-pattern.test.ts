import { TestWorkflowEnvironment } from '@temporalio/testing';
import { WorkflowUpdateFailedError } from '@temporalio/client';
import { Worker } from '@temporalio/worker';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import * as activities from '../design-patterns/entity-workflow/activities';
import {
  deleteSignal,
  getStateQuery,
  suspendSignal,
  updateProfileUpdate,
  userAccountWorkflow,
} from '../design-patterns/entity-workflow/workflows';

const taskQueue = 'entity-workflow';

describe('Entity Workflow design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;

  before(async () => {
    // The dev server suggests Continue-As-New after 30 history events, so the
    // tests can watch the entity carry its state into a new run.
    testEnv = await TestWorkflowEnvironment.createLocal({
      server: { extraArgs: ['--dynamic-config-value', 'limit.historyCount.suggestContinueAsNew=30'] },
    });
  });

  after(async () => {
    await testEnv?.teardown();
  });

  async function newWorker(): Promise<Worker> {
    return Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue,
      workflowsPath: require.resolve('../design-patterns/entity-workflow/workflows'),
      activities,
    });
  }

  function start(userId: string) {
    return testEnv.client.workflow.start(userAccountWorkflow, { workflowId: userId, taskQueue, args: [{ userId }] });
  }

  it('changes the entity through handlers and completes on delete', async () => {
    const worker = await newWorker();
    await worker.runUntil(async () => {
      const handle = await start('user-ts-1');
      const profile = { name: 'Ada', email: 'ada@example.com' };

      await handle.executeUpdate(updateProfileUpdate, { args: [profile] });
      assert.deepEqual((await handle.query(getStateQuery)).profile, profile);

      await assert.rejects(
        handle.executeUpdate(updateProfileUpdate, { args: [{ name: 'Ada', email: 'nope' }] }),
        WorkflowUpdateFailedError,
      );
      assert.deepEqual((await handle.query(getStateQuery)).profile, profile);

      await handle.signal(suspendSignal);
      assert.equal((await handle.query(getStateQuery)).status, 'SUSPENDED');

      await handle.signal(deleteSignal);
      await handle.result();
      assert.equal((await handle.query(getStateQuery)).status, 'DELETED');
    });
  });

  it('lets an Update in flight finish before completing on delete', async () => {
    // No Worker yet, so the Update and the delete Signal reach the Workflow in
    // the same Workflow Task. The Update's Activity is still running when the
    // Workflow sees the delete.
    const handle = await start('user-ts-2');
    const profile = { name: 'Ada', email: 'ada@example.com' };
    const update = handle.executeUpdate(updateProfileUpdate, { args: [profile] });
    update.catch(() => undefined);
    await handle.signal(deleteSignal);

    const worker = await newWorker();
    await worker.runUntil(async () => {
      await update;
      await handle.result();
      const state = await handle.query(getStateQuery);
      assert.deepEqual(state.profile, profile);
      assert.equal(state.status, 'DELETED');
    });
  });

  it('carries state into the next run on Continue-As-New', async () => {
    const worker = await newWorker();
    await worker.runUntil(async () => {
      const handle = await start('user-ts-3');
      const firstRun = (await handle.describe()).runId;
      const { createdAt } = await handle.query(getStateQuery);

      // Each Update adds history events. Keep going until the server suggests Continue-As-New.
      const latest = testEnv.client.workflow.getHandle('user-ts-3');
      let email = '';
      for (let i = 0; ; i++) {
        assert.ok(i < 30, 'the Workflow never continued as new');
        email = `ada-${i}@example.com`;
        await latest.executeUpdate(updateProfileUpdate, { args: [{ name: 'Ada', email }] });
        if ((await latest.describe()).runId !== firstRun) break;
      }

      const old = await testEnv.client.workflow.getHandle('user-ts-3', firstRun).describe();
      assert.equal(old.status.name, 'CONTINUED_AS_NEW');
      const state = await latest.query(getStateQuery);
      assert.equal(state.profile?.email, email);
      assert.equal(state.status, 'ACTIVE');
      assert.equal(state.createdAt, createdAt);

      await latest.signal(deleteSignal);
    });
  });
});
