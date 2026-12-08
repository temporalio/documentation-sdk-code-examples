// @@@SNIPSTART typescript-pattern-activity-dependency-injection-workflow
import { proxyActivities } from '@temporalio/workflow';
import type { createActivities } from './activities';

// Use ReturnType to extract the Activity types from the factory function
const { chargeCustomer, sendReceipt } = proxyActivities<ReturnType<typeof createActivities>>({
  startToCloseTimeout: '30s',
});

export async function paymentWorkflow(orderId: string, amount: number, email: string): Promise<void> {
  const receiptId = await chargeCustomer(orderId, amount);
  await sendReceipt(email, receiptId);
}
// @@@SNIPEND
