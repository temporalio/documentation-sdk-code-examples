import { TestWorkflowEnvironment } from '@temporalio/testing';
import { WorkflowUpdateFailedError } from '@temporalio/client';
import { Worker } from '@temporalio/worker';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import {
  MAX_TASKS,
  assignTaskUpdate,
  getTasksQuery,
  taskWorkflow,
} from '../design-patterns/request-response-via-updates/workflows';

const taskQueue = 'request-response-via-updates';

describe('Request-Response via Updates design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;
  let worker: Worker;
  let running: Promise<void>;

  before(async () => {
    testEnv = await TestWorkflowEnvironment.createLocal();
    worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue,
      workflowsPath: require.resolve('../design-patterns/request-response-via-updates/workflows'),
    });
    running = worker.run();
  });

  after(async () => {
    worker?.shutdown();
    await running;
    await testEnv?.teardown();
  });

  it('returns a typed result from each Update', async () => {
    const handle = await testEnv.client.workflow.start(taskWorkflow, { workflowId: 'tasks-ts-1', taskQueue });

    const first = await handle.executeUpdate(assignTaskUpdate, { args: ['review'] });
    const second = await handle.executeUpdate(assignTaskUpdate, { args: ['deploy'] });

    assert.equal(first.taskName, 'review');
    assert.equal(first.totalTasks, 1);
    assert.equal(second.totalTasks, 2);
    assert.ok(first.assignmentId);
    assert.notEqual(first.assignmentId, second.assignmentId);
    assert.deepEqual(await handle.query(getTasksQuery), ['review', 'deploy']);
  });

  it('rejects Updates past the task limit', async () => {
    const handle = await testEnv.client.workflow.start(taskWorkflow, { workflowId: 'tasks-ts-2', taskQueue });
    for (let i = 0; i < MAX_TASKS; i++) {
      await handle.executeUpdate(assignTaskUpdate, { args: [`task-${i}`] });
    }

    await assert.rejects(handle.executeUpdate(assignTaskUpdate, { args: ['one-too-many'] }), (err: unknown) => {
      assert.ok(err instanceof WorkflowUpdateFailedError);
      assert.match(String(err.cause), /Task limit reached/);
      return true;
    });
    assert.equal((await handle.query(getTasksQuery)).length, MAX_TASKS);
  });
});
