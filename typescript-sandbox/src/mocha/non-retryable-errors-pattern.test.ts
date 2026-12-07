import { MockActivityEnvironment, TestWorkflowEnvironment } from '@temporalio/testing';
import { ApplicationFailure } from '@temporalio/common';
import { Worker } from '@temporalio/worker';
import { after, before, beforeEach, describe, it } from 'mocha';
import assert from 'assert';
import { createServer, Server } from 'http';
import { AddressInfo } from 'net';
import * as activities from '../design-patterns/non-retryable-errors/activities';
import { setOrdersApi } from '../design-patterns/non-retryable-errors/orders-api';
import * as throwSite from '../design-patterns/non-retryable-errors/throw-site-activities';
import { orderWorkflow } from '../design-patterns/non-retryable-errors/workflows';

// A local orders API. Order IDs choose the response: "missing" returns 404,
// "invalid" returns 422, "flaky" returns 503 once and then 200, and anything else returns 200.
let requests: string[] = [];
const server: Server = createServer((req, res) => {
  const path = req.url ?? '';
  requests.push(path);
  const orderId = path.split('/')[2];
  const send = (status: number, body: object) => {
    res.writeHead(status, { 'Content-Type': 'application/json' });
    res.end(JSON.stringify(body));
  };
  if (orderId === 'missing') return send(404, {});
  if (orderId === 'invalid') return send(422, { detail: 'quantity must be positive' });
  if (orderId === 'flaky' && requests.filter((r) => r === path).length === 1) return send(503, {});
  return send(200, { confirmation_id: `conf-${orderId}` });
});

describe('Non-Retryable Errors design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;
  let n = 0;

  before(async () => {
    await new Promise<void>((resolve) => server.listen(0, '127.0.0.1', resolve));
    setOrdersApi(`http://127.0.0.1:${(server.address() as AddressInfo).port}`);
    testEnv = await TestWorkflowEnvironment.createTimeSkipping();
  });

  after(async () => {
    await testEnv?.teardown();
    server.close();
  });

  beforeEach(() => {
    requests = [];
  });

  for (const [orderId, type] of [
    ['missing', 'OrderNotFoundError'],
    ['invalid', 'ValidationError'],
  ]) {
    it(`marks ${type} non-retryable at the throw site`, async () => {
      await assert.rejects(new MockActivityEnvironment().run(throwSite.processOrder, orderId), (err: unknown) => {
        assert.ok(err instanceof ApplicationFailure);
        assert.equal(err.type, type);
        assert.equal(err.nonRetryable, true);
        return true;
      });
    });
  }

  async function run(orderId: string): Promise<string> {
    const worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue: 'orders',
      workflowsPath: require.resolve('../design-patterns/non-retryable-errors/workflows'),
      activities,
    });
    return worker.runUntil(
      testEnv.client.workflow.execute(orderWorkflow, {
        taskQueue: 'orders',
        workflowId: `order-ts-${++n}`,
        args: [orderId],
      }),
    );
  }

  it('stops on a listed type after one attempt and handles it', async () => {
    assert.equal(await run('missing'), 'Order not found: Order missing not found');
    assert.deepEqual(requests, ['/orders/missing/process']);
  });

  it('handles a validation error', async () => {
    assert.equal(await run('invalid'), 'Order rejected: Order invalid rejected: quantity must be positive');
    assert.equal(requests.length, 1);
  });

  it('still retries other errors', async () => {
    assert.equal(await run('flaky'), 'conf-flaky');
    assert.equal(requests.length, 2);
  });
});
