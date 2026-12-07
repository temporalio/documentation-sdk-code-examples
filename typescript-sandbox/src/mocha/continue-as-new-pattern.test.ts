import { TestWorkflowEnvironment } from '@temporalio/testing';
import { Worker } from '@temporalio/worker';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import * as activities from '../design-patterns/continue-as-new/activities';
import {
  dataProcessorWithSuggestionWorkflow,
  dataProcessorWorkflow,
} from '../design-patterns/continue-as-new/workflows';

const taskQueue = 'continue-as-new';

describe('Continue-As-New design pattern', function () {
  this.timeout(120_000);
  let testEnv: TestWorkflowEnvironment;
  let worker: Worker;
  let running: Promise<void>;

  before(async () => {
    // The dev server suggests Continue-As-New after 100 history events, so the
    // suggestion example continues as new partway through a batch.
    testEnv = await TestWorkflowEnvironment.createLocal({
      server: { extraArgs: ['--dynamic-config-value', 'limit.historyCount.suggestContinueAsNew=100'] },
    });
    worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue,
      workflowsPath: require.resolve('../design-patterns/continue-as-new/workflows'),
      activities,
    });
    running = worker.run();
  });

  after(async () => {
    worker?.shutdown();
    await running;
    await testEnv?.teardown();
  });

  // Runs the Workflow and returns its result and how many runs it took,
  // following each run's Continue-As-New event to the next.
  async function execute(
    workflowId: string,
    workflow: typeof dataProcessorWorkflow | typeof dataProcessorWithSuggestionWorkflow,
  ): Promise<[number, number]> {
    const handle = await testEnv.client.workflow.start(workflow, { workflowId, taskQueue, args: [''] });
    const total = await handle.result();

    let runs = 1;
    for (let runId = await nextRunId(workflowId, handle.firstExecutionRunId); runId; runs++) {
      runId = await nextRunId(workflowId, runId);
    }
    return [total, runs];
  }

  // The run that this run continued as new into, or undefined if it closed another way.
  async function nextRunId(workflowId: string, runId: string): Promise<string | undefined> {
    const history = await testEnv.client.workflow.getHandle(workflowId, runId).fetchHistory();
    const events = history.events ?? [];
    return events[events.length - 1]?.workflowExecutionContinuedAsNewEventAttributes?.newExecutionRunId ?? undefined;
  }

  it('continues as new after each full batch until the data runs out', async () => {
    const [total, runs] = await execute('data-ts-batch', dataProcessorWorkflow);
    assert.equal(total, activities.TOTAL_RECORDS);
    assert.equal(runs, 3); // 100 + 100 + 50 records
  });

  it('continues as new on the suggestion without losing records', async () => {
    const [total, runs] = await execute('data-ts-suggested', dataProcessorWithSuggestionWorkflow);
    assert.equal(total, activities.TOTAL_RECORDS);
    assert.ok(runs > 1, `expected more than one run, got ${runs}`);
  });
});
