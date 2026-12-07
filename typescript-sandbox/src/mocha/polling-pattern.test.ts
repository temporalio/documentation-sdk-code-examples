import { TestWorkflowEnvironment } from '@temporalio/testing';
import { Worker } from '@temporalio/worker';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import { externalService } from '../design-patterns/polling/external-service';
import * as frequentActivities from '../design-patterns/polling/frequent/activities';
import { frequentPollingWorkflow } from '../design-patterns/polling/frequent/workflows';
import * as infrequentActivities from '../design-patterns/polling/infrequent/activities';
import { infrequentPollingWorkflow } from '../design-patterns/polling/infrequent/workflows';
import * as periodicActivities from '../design-patterns/polling/periodic-sequence/activities';
import { periodicPollingWorkflow } from '../design-patterns/polling/periodic-sequence/workflows';

// Counts Activity attempts, including retries, by wrapping doPoll.
function counting(activities: { doPoll: () => Promise<string> }) {
  const counter = { attempts: 0 };
  return {
    counter,
    activities: {
      async doPoll() {
        counter.attempts++;
        return activities.doPoll();
      },
    },
  };
}

describe('Polling design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;

  before(async () => {
    testEnv = await TestWorkflowEnvironment.createTimeSkipping();
  });

  after(async () => {
    await testEnv?.teardown();
  });

  // Each strategy defines its own doPoll, so each gets its own Worker and Task Queue.
  async function run<T>(strategy: string, activities: object, fn: (taskQueue: string) => Promise<T>): Promise<T> {
    const taskQueue = `polling-${strategy}`;
    const worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue,
      workflowsPath: require.resolve(`../design-patterns/polling/${strategy}/workflows`),
      activities,
    });
    return worker.runUntil(fn(taskQueue));
  }

  it('frequent polling loops inside one Activity attempt', async () => {
    externalService.reset(3);
    const { counter, activities } = counting(frequentActivities);
    const result = await run('frequent', activities, (taskQueue) =>
      testEnv.client.workflow.execute(frequentPollingWorkflow, { workflowId: 'polling-ts-frequent', taskQueue }),
    );

    assert.equal(result, 'COMPLETED');
    assert.equal(externalService.calls, 3);
    assert.equal(counter.attempts, 1);
  });

  it('infrequent polling checks once per retry attempt', async () => {
    externalService.reset(3);
    const { counter, activities } = counting(infrequentActivities);
    const start = await testEnv.currentTimeMs();
    const result = await run('infrequent', activities, (taskQueue) =>
      testEnv.client.workflow.execute(infrequentPollingWorkflow, { workflowId: 'polling-ts-infrequent', taskQueue }),
    );

    assert.equal(result, 'COMPLETED');
    assert.equal(counter.attempts, 3);
    assert.ok((await testEnv.currentTimeMs()) - start >= 2 * 60_000, 'two 60-second retry intervals');
  });

  it('the periodic child continues as new after ten attempts', async () => {
    externalService.reset(12);
    const result = await run('periodic-sequence', periodicActivities, async (taskQueue) => {
      const result = await testEnv.client.workflow.execute(periodicPollingWorkflow, {
        workflowId: 'polling-ts-periodic',
        taskQueue,
      });
      // The child's last run was started by Continue-As-New from an earlier run.
      const history = await testEnv.client.workflow.getHandle('ChildWorkflowPoll').fetchHistory();
      const started = history.events?.[0]?.workflowExecutionStartedEventAttributes;
      assert.ok(started?.continuedExecutionRunId, 'the child continued as new');
      return result;
    });

    assert.equal(result, 'COMPLETED');
    assert.equal(externalService.calls, 12);
  });
});
