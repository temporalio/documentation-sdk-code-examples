import { TestWorkflowEnvironment } from '@temporalio/testing';
import { WorkflowFailedError } from '@temporalio/client';
import { Worker } from '@temporalio/worker';
import { after, before, beforeEach, describe, it } from 'mocha';
import assert from 'assert';
import * as activities from '../design-patterns/parallel-execution/activities';
import {
  processBatch,
  processInParallel,
  processWithErrorHandling,
} from '../design-patterns/parallel-execution/workflows';

const taskQueue = 'parallel-execution-pattern';

// Wraps the process Activity and records the most Activities running at once.
let inFlight = 0;
let maxInFlight = 0;
async function process(item: string): Promise<string> {
  inFlight++;
  maxInFlight = Math.max(maxInFlight, inFlight);
  await new Promise((resolve) => setTimeout(resolve, 200));
  inFlight--;
  return activities.process(item);
}

describe('Parallel Execution design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;
  let worker: Worker;
  let running: Promise<void>;

  before(async () => {
    testEnv = await TestWorkflowEnvironment.createLocal();
    worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue,
      workflowsPath: require.resolve('../design-patterns/parallel-execution/workflows'),
      activities: { process },
    });
    running = worker.run();
  });

  after(async () => {
    worker?.shutdown();
    await running;
    await testEnv?.teardown();
  });

  beforeEach(() => {
    maxInFlight = 0;
  });

  it('runs every Activity at once and returns results in order', async () => {
    const results = await testEnv.client.workflow.execute(processInParallel, {
      args: [['a', 'b', 'c', 'd']],
      workflowId: 'parallel-pattern-basic',
      taskQueue,
    });
    assert.deepEqual(results, ['processed a', 'processed b', 'processed c', 'processed d']);
    assert.equal(maxInFlight, 4);
  });

  it('fails when any Activity fails', async () => {
    await assert.rejects(
      testEnv.client.workflow.execute(processInParallel, {
        args: [['a', 'invalid-b']],
        workflowId: 'parallel-pattern-basic-failure',
        taskQueue,
      }),
      WorkflowFailedError,
    );
  });

  it('never runs more than maxParallel Activities at once', async () => {
    const results = await testEnv.client.workflow.execute(processBatch, {
      args: [['a', 'b', 'c', 'd', 'e'], 2],
      workflowId: 'parallel-pattern-batch',
      taskQueue,
    });
    assert.deepEqual(results, ['processed a', 'processed b', 'processed c', 'processed d', 'processed e']);
    assert.equal(maxInFlight, 2);
  });

  it('returns partial results when some Activities fail', async () => {
    const results = await testEnv.client.workflow.execute(processWithErrorHandling, {
      args: [['a', 'invalid-b', 'c']],
      workflowId: 'parallel-pattern-error-handling',
      taskQueue,
    });
    assert.deepEqual(results[0], { item: 'a', output: 'processed a' });
    assert.equal(results[1].item, 'invalid-b');
    assert.equal(results[1].output, undefined);
    assert.match(results[1].error ?? '', /Activity task failed/);
    assert.deepEqual(results[2], { item: 'c', output: 'processed c' });
  });
});
