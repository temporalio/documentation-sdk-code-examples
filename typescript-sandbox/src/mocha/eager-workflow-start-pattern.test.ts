import { TestWorkflowEnvironment } from '@temporalio/testing';
import { NativeConnection, Worker } from '@temporalio/worker';
import { Client, Connection } from '@temporalio/client';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import { randomUUID } from 'crypto';
import * as activities from '../design-patterns/eager-workflow-start/activities';
import { TASK_QUEUE } from '../design-patterns/eager-workflow-start/shared';
import { runTransaction } from '../design-patterns/eager-workflow-start/starter';
import { transactionWorkflow } from '../design-patterns/eager-workflow-start/workflows';

describe('Eager Workflow Start design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;

  before(async () => {
    testEnv = await TestWorkflowEnvironment.createLocal();
  });

  after(async () => {
    await testEnv?.teardown();
  });

  async function startedEagerly(client: Client, workflowId: string): Promise<boolean> {
    const history = await client.workflow.getHandle(workflowId).fetchHistory();
    return Boolean(history.events?.[0].workflowExecutionStartedEventAttributes?.eagerExecutionAccepted);
  }

  it('runs the first Workflow Task eagerly from the starter', async () => {
    const result = await runTransaction(testEnv.nativeConnection);
    assert.ok(result.id.startsWith('tx-'));
    assert.equal(result.status, 'SETTLED');

    // The server handed the first Workflow Task to the starter's own Worker.
    assert.ok(await startedEagerly(testEnv.client, 'eager-workflow-start-demo'));
  });

  it('gives no eager task to a Worker on another NativeConnection', async () => {
    const worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue: TASK_QUEUE,
      workflowsPath: require.resolve('../design-patterns/eager-workflow-start/workflows'),
      activities,
    });
    // The Worker and the starter use separate connections, as in separate processes.
    const connection = await NativeConnection.connect({ address: testEnv.address });
    const starter = new Client({ connection });
    try {
      const workflowId = `eager-ts-${randomUUID()}`;
      await worker.runUntil(async () => {
        const handle = await starter.workflow.start(transactionWorkflow, {
          args: [{ amount: 100.0, currency: 'USD' }],
          workflowId,
          taskQueue: TASK_QUEUE,
          requestEagerStart: true,
        });
        // The start falls back to normal dispatch and still completes.
        assert.equal((await handle.result()).status, 'SETTLED');
      });
      assert.equal(await startedEagerly(starter, workflowId), false);
    } finally {
      await connection.close();
    }
  });

  it('rejects an eager start from a Client on a Connection', async () => {
    const connection = await Connection.connect({ address: testEnv.address });
    try {
      const starter = new Client({ connection });
      await assert.rejects(
        starter.workflow.start(transactionWorkflow, {
          args: [{ amount: 100.0, currency: 'USD' }],
          workflowId: `eager-ts-${randomUUID()}`,
          taskQueue: TASK_QUEUE,
          requestEagerStart: true,
        }),
        /requires a NativeConnection shared between client and worker/,
      );
    } finally {
      await connection.close();
    }
  });
});
