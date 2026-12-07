import { TestWorkflowEnvironment } from '@temporalio/testing';
import { WorkflowHandle } from '@temporalio/client';
import { Worker } from '@temporalio/worker';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import { scheduleNotification, startDelayedWorkflow } from '../design-patterns/delayed-start/client';
import { TASK_QUEUE } from '../design-patterns/delayed-start/shared';
import { delayedOrderWorkflow } from '../design-patterns/delayed-start/workflows';

// Start delays are server behavior, so these tests run against a dev server.
// They check the delay recorded on the execution instead of waiting it out.
describe('Delayed Start design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;
  let worker: Worker;
  let running: Promise<void>;

  before(async () => {
    testEnv = await TestWorkflowEnvironment.createLocal();
    worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue: TASK_QUEUE,
      workflowsPath: require.resolve('../design-patterns/delayed-start/workflows'),
    });
    running = worker.run();
  });

  after(async () => {
    worker?.shutdown();
    await running;
    await testEnv?.teardown();
  });

  // The start delay in seconds, and whether any Workflow Task has started yet.
  async function delay(handle: WorkflowHandle): Promise<[number, boolean]> {
    const events = (await handle.fetchHistory()).events ?? [];
    const backoff = events[0]?.workflowExecutionStartedEventAttributes?.firstWorkflowTaskBackoff?.seconds;
    const taskStarted = events.some((e) => e.workflowTaskStartedEventAttributes);
    return [Number(backoff ?? 0), taskStarted];
  }

  const pause = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms));

  it('creates the Workflow without running it during the delay', async () => {
    const handle = await startDelayedWorkflow(testEnv.client);
    await pause(1000);

    const [backoff, taskStarted] = await delay(handle);
    assert.equal(backoff, 30);
    assert.equal(taskStarted, false);
    await handle.terminate('test cleanup');
  });

  it('delays the notification by one hour', async () => {
    const handle = await scheduleNotification(testEnv.client);

    const [backoff] = await delay(handle);
    assert.equal(backoff, 3600);
    await handle.terminate('test cleanup');
  });

  it('keeps waiting on a regular Signal, and Signal-With-Start ends the delay', async () => {
    const options = { workflowId: 'order-ts-1', taskQueue: TASK_QUEUE, startDelay: '1 hour' } as const;
    const handle = await testEnv.client.workflow.start(delayedOrderWorkflow, { ...options, args: ['order-1'] });

    // A regular Signal is buffered; the Workflow still hasn't run.
    await handle.signal('cancel');
    await pause(1000);
    assert.equal((await delay(handle))[1], false);

    // Signal-With-Start ends the delay, and the Workflow sees the cancel Signals.
    await testEnv.client.workflow.signalWithStart(delayedOrderWorkflow, {
      ...options,
      args: ['order-1'],
      signal: 'cancel',
    });
    await handle.result();
    assert.equal(await handle.query<string>('getStatus'), 'CANCELLED');
  });

  it('processes an order that was not cancelled', async () => {
    const handle = await testEnv.client.workflow.start(delayedOrderWorkflow, {
      workflowId: 'order-ts-2',
      taskQueue: TASK_QUEUE,
      args: ['order-2'],
    });
    await handle.result();
    assert.equal(await handle.query<string>('getStatus'), 'COMPLETED');
  });
});
