// @@@SNIPSTART typescript-pattern-activity-dependency-injection-breaker-worker
import { Worker } from '@temporalio/worker';
import CircuitBreaker from 'opossum';
import { FakePaymentAPI, InMemoryEmailClient, PaymentAPI } from '../clients';
import { createActivities } from './activities';

export function newBreaker(paymentApi: PaymentAPI): CircuitBreaker<[string, number], string> {
  return new CircuitBreaker((orderId: string, amount: number) => paymentApi.charge(orderId, amount), {
    errorThresholdPercentage: 50,
    resetTimeout: 30000, // cool-down in ms
  });
}

async function run() {
  // Construct the breaker once at Worker startup so its failure
  // counters are shared across all Activity executions.
  const breaker = newBreaker(new FakePaymentAPI());

  const worker = await Worker.create({
    taskQueue: 'payment',
    workflowsPath: require.resolve('../workflows'),
    activities: createActivities(breaker, new InMemoryEmailClient()),
  });

  await worker.run();
}

if (require.main === module) {
  run().catch((err) => {
    console.error(err);
    process.exit(1);
  });
}
// @@@SNIPEND
