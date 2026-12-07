// @@@SNIPSTART typescript-pattern-non-retryable-errors-throw-site
import { ApplicationFailure } from '@temporalio/activity';
import { ORDERS_API } from './orders-api';

export async function processOrder(orderId: string): Promise<string> {
  const response = await fetch(`${ORDERS_API}/orders/${orderId}/process`, { method: 'POST' });
  if (response.status === 404) {
    throw ApplicationFailure.nonRetryable(`Order ${orderId} not found`, 'OrderNotFoundError');
  }
  if (response.status === 422) {
    const body = (await response.json()) as { detail?: string };
    throw ApplicationFailure.nonRetryable(
      `Order ${orderId} rejected: ${body.detail ?? 'validation error'}`,
      'ValidationError',
    );
  }

  if (!response.ok) throw new Error(`API error ${response.status}`);
  const body = (await response.json()) as { confirmation_id: string };
  return body.confirmation_id;
}
// @@@SNIPEND
