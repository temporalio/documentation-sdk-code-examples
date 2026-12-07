import { TestWorkflowEnvironment } from '@temporalio/testing';
import { Worker } from '@temporalio/worker';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import { createServer } from 'http';
import { AddressInfo } from 'net';
import * as activities from '../design-patterns/delayed-retry/activities';
import * as backoffActivities from '../design-patterns/delayed-retry/backoff-activities';
import { setDownstreamFailures } from '../design-patterns/delayed-retry/services';
import { apiWorkflow, processWorkflow } from '../design-patterns/delayed-retry/workflows';

// A local API. "/rate-limited/<seconds>" returns 429 with that Retry-After on its first
// call, "/rate-limited" returns 429 without the header on its first call, and every
// other call returns 200.
const calls = new Map<string, number>();
const server = createServer((req, res) => {
  const path = req.url ?? '';
  const count = (calls.get(path) ?? 0) + 1;
  calls.set(path, count);
  const parts = path.split('/');
  const index = parts.indexOf('rate-limited');
  if (index >= 0 && count === 1) {
    const headers: Record<string, string> = parts[index + 1] ? { 'Retry-After': parts[index + 1] } : {};
    res.writeHead(429, headers);
    return res.end();
  }
  res.writeHead(200);
  res.end(`response from ${path}`);
});

// Runs on a real dev server so the delays between attempts can be measured in real time.
describe('Delayed Retry design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;
  let worker: Worker;
  let running: Promise<void>;
  let baseUrl: string;
  let started: number[] = [];
  let n = 0;

  before(async () => {
    await new Promise<void>((resolve) => server.listen(0, '127.0.0.1', resolve));
    baseUrl = `http://127.0.0.1:${(server.address() as AddressInfo).port}`;
    testEnv = await TestWorkflowEnvironment.createLocal();
    // Wrap the Activities to record when each attempt started.
    worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue: 'delayed-retry',
      workflowsPath: require.resolve('../design-patterns/delayed-retry/workflows'),
      activities: {
        async callApi(endpoint: string) {
          started.push(Date.now());
          return activities.callApi(endpoint);
        },
        async process(input: string) {
          started.push(Date.now());
          return backoffActivities.process(input);
        },
      },
    });
    running = worker.run();
  });

  after(async () => {
    worker?.shutdown();
    await running;
    await testEnv?.teardown();
    server.close();
  });

  // Runs the Workflow and returns its result and the whole seconds between attempts.
  async function run(workflow: typeof apiWorkflow | typeof processWorkflow, arg: string): Promise<[string, number[]]> {
    started = [];
    const result = await testEnv.client.workflow.execute(workflow, {
      taskQueue: 'delayed-retry',
      workflowId: `retry-ts-${++n}`,
      args: [arg],
    });
    return [result, started.slice(1).map((t, i) => Math.round((t - started[i]) / 1000))];
  }

  it('uses the Retry-After header as the next retry delay', async () => {
    const [result, delays] = await run(apiWorkflow, `${baseUrl}/rate-limited/5`);
    assert.equal(result, 'response from /rate-limited/5');
    assert.deepEqual(delays, [5]); // Not the RetryPolicy's 1 second
  });

  it('falls back to the RetryPolicy interval without the header', async () => {
    const [result, delays] = await run(apiWorkflow, `${baseUrl}/rate-limited`);
    assert.equal(result, 'response from /rate-limited');
    assert.deepEqual(delays, [1]);
  });

  it('grows the delay with the attempt number', async () => {
    setDownstreamFailures(2);
    const [result, delays] = await run(processWorkflow, 'job-1');
    assert.equal(result, 'processed job-1');
    assert.deepEqual(delays, [3, 6]);
  });
});
