import { MockActivityEnvironment, TestWorkflowEnvironment } from '@temporalio/testing';
import { NativeConnection } from '@temporalio/worker';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import { randomUUID } from 'crypto';
import type CircuitBreaker from 'opossum';
import { createActivities } from '../design-patterns/activity-dependency-injection/activities';
import { createActivities as createBreakerActivities } from '../design-patterns/activity-dependency-injection/circuit-breaker/activities';
import { newBreaker } from '../design-patterns/activity-dependency-injection/circuit-breaker/worker';
import {
  FakePaymentAPI,
  InMemoryDB,
  InMemoryEmailClient,
} from '../design-patterns/activity-dependency-injection/clients';
import { createWorker } from '../design-patterns/activity-dependency-injection/worker';
import { paymentWorkflow } from '../design-patterns/activity-dependency-injection/workflows';

const ATTEMPTS = 10;

describe('Activity Dependency Injection design pattern', function () {
  this.timeout(60_000);

  it('runs the Activities against injected in-memory dependencies', async () => {
    const db = new InMemoryDB();
    const emailClient = new InMemoryEmailClient();
    const activities = createActivities(db, emailClient);
    const env = new MockActivityEnvironment();

    const receiptId = await env.run(activities.chargeCustomer, 'order-1', 4200);
    await env.run(activities.sendReceipt, 'customer@example.com', receiptId);

    assert.strictEqual(receiptId, 'receipt-order-1');
    assert.deepStrictEqual(db.payments, [['order-1', 4200]]);
    assert.deepStrictEqual(emailClient.sent, [['customer@example.com', 'Payment Receipt', 'receipt-order-1']]);
  });

  describe('Worker', () => {
    let testEnv: TestWorkflowEnvironment;
    let connection: NativeConnection;

    before(async () => {
      testEnv = await TestWorkflowEnvironment.createLocal();
      connection = await NativeConnection.connect({ address: testEnv.address });
    });

    after(async () => {
      await connection?.close();
      await testEnv?.teardown();
    });

    it('shares the injected dependencies across Workflow Executions', async () => {
      const db = new InMemoryDB();
      const emailClient = new InMemoryEmailClient();
      const worker = await createWorker(connection, createActivities(db, emailClient));

      await worker.runUntil(async () => {
        for (const i of [1, 2, 3]) {
          await testEnv.client.workflow.execute(paymentWorkflow, {
            taskQueue: 'payment',
            workflowId: `payment-${randomUUID()}`,
            args: [`order-${i}`, i * 100, `customer${i}@example.com`],
          });
        }
      });

      assert.deepStrictEqual(db.payments.sort(), [
        ['order-1', 100],
        ['order-2', 200],
        ['order-3', 300],
      ]);
      assert.deepStrictEqual(
        emailClient.sent.sort(),
        [1, 2, 3].map((i) => [`customer${i}@example.com`, 'Payment Receipt', `receipt-order-${i}`]),
      );
    });
  });

  describe('circuit breaker', () => {
    const breakers: CircuitBreaker[] = [];

    after(() => {
      for (const breaker of breakers) breaker.shutdown();
    });

    function track<T extends CircuitBreaker<[string, number], string>>(breaker: T): T {
      breakers.push(breaker as unknown as CircuitBreaker);
      return breaker;
    }

    async function chargeWhileDown(
      api: FakePaymentAPI,
      breakerFor: () => CircuitBreaker<[string, number], string>,
    ): Promise<Error[]> {
      const errors: Error[] = [];
      for (let i = 0; i < ATTEMPTS; i++) {
        const activities = createBreakerActivities(breakerFor(), new InMemoryEmailClient());
        await assert.rejects(new MockActivityEnvironment().run(activities.chargeCustomer, 'order-1', 100), (err) => {
          errors.push(err as Error);
          return true;
        });
      }
      return errors;
    }

    it('opens a shared breaker and stops calling the API', async () => {
      const api = new FakePaymentAPI(true);
      const breaker = track(newBreaker(api));

      const errors = await chargeWhileDown(api, () => breaker);

      // With no volume threshold, opossum opens on the first failure: 100% is over 50%.
      assert.strictEqual(api.calls, 1);
      assert.ok(breaker.opened);
      assert.strictEqual(errors[0].message, 'payment API unavailable');
      for (const err of errors.slice(1)) {
        assert.strictEqual((err as Error & { code?: string }).code, 'EOPENBREAKER');
      }
    });

    it('never opens a breaker created per execution', async () => {
      const api = new FakePaymentAPI(true);

      const errors = await chargeWhileDown(api, () => track(newBreaker(api)));

      assert.strictEqual(api.calls, ATTEMPTS);
      for (const err of errors) {
        assert.strictEqual(err.message, 'payment API unavailable');
      }
    });

    it('passes the result through when the API is healthy', async () => {
      const activities = createBreakerActivities(track(newBreaker(new FakePaymentAPI())), new InMemoryEmailClient());
      assert.strictEqual(
        await new MockActivityEnvironment().run(activities.chargeCustomer, 'order-1', 100),
        'charge-order-1',
      );
    });
  });
});
