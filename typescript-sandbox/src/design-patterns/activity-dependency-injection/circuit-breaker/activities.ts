// @@@SNIPSTART typescript-pattern-activity-dependency-injection-breaker-activities
import CircuitBreaker from 'opossum';
import type { EmailClient } from '../activities';

export const createActivities = (breaker: CircuitBreaker<[string, number], string>, emailClient: EmailClient) => ({
  async chargeCustomer(orderId: string, amount: number): Promise<string> {
    // Rejects with an EOPENBREAKER error when the breaker is open.
    return breaker.fire(orderId, amount);
  },

  async sendReceipt(email: string, receiptId: string): Promise<void> {
    await emailClient.send(email, 'Payment Receipt', receiptId);
  },
});
// @@@SNIPEND
