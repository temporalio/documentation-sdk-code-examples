import { TestWorkflowEnvironment } from '@temporalio/testing';
import { Worker } from '@temporalio/worker';
import { temporal } from '@temporalio/proto';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import { randomUUID } from 'crypto';
import * as activities from '../design-patterns/local-activities/activities';
import { TASK_QUEUE } from '../design-patterns/local-activities/shared';
import { transactionWorkflow } from '../design-patterns/local-activities/workflows';

const { EventType } = temporal.api.enums.v1;

describe('Local Activities design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;

  before(async () => {
    testEnv = await TestWorkflowEnvironment.createLocal();
  });

  after(async () => {
    await testEnv?.teardown();
  });

  it('runs all three Activities in one Workflow Task', async () => {
    const worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue: TASK_QUEUE,
      workflowsPath: require.resolve('../design-patterns/local-activities/workflows'),
      activities,
    });

    await worker.runUntil(async () => {
      const handle = await testEnv.client.workflow.start(transactionWorkflow, {
        taskQueue: TASK_QUEUE,
        workflowId: `local-activities-ts-${randomUUID()}`,
        args: [{ id: 'tx-1', amount: 100 }],
      });
      assert.deepEqual(await handle.result(), { id: 'tx-1', amount: 100, status: 'settled' });

      const history = await handle.fetchHistory();
      const count = (type: temporal.api.enums.v1.EventType) =>
        (history.events ?? []).filter((e) => e.eventType === type).length;
      // Each Local Activity is recorded as a marker, not as Activity Task events.
      assert.equal(count(EventType.EVENT_TYPE_MARKER_RECORDED), 3);
      assert.equal(count(EventType.EVENT_TYPE_ACTIVITY_TASK_SCHEDULED), 0);
      // All three ran inside a single Workflow Task.
      assert.equal(count(EventType.EVENT_TYPE_WORKFLOW_TASK_COMPLETED), 1);
    });
  });
});
