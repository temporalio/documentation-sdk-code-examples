import { ApplicationFailure } from '@temporalio/activity';
import { ORDERS_API } from './orders-api';

// @@@SNIPSTART typescript-pattern-non-retryable-errors-policy-activity
export async function processOrder(orderId: string): Promise<string> {
  const response = await fetch(`${ORDERS_API}/orders/${orderId}/process`, { method: 'POST' });
  if (response.status === 404) {
    // Use ApplicationFailure.create, not .nonRetryable
    throw ApplicationFailure.create({ message: `Order ${orderId} not found`, type: 'OrderNotFoundError' });
  }
  if (response.status === 422) {
    const body = (await response.json()) as { detail?: string };
    throw ApplicationFailure.create({
      message: `Order ${orderId} rejected: ${body.detail ?? 'validation error'}`,
      type: 'ValidationError',
    });
  }
  if (!response.ok) throw new Error(`API error ${response.status}`);
  const body = (await response.json()) as { confirmation_id: string };
  return body.confirmation_id;
}
// @@@SNIPEND
