// @@@SNIPSTART typescript-pattern-activity-dependency-injection-activities
export interface DB {
  processPayment(orderId: string, amount: number): Promise<string>;
}

export interface EmailClient {
  send(to: string, subject: string, body: string): Promise<void>;
}

export const createActivities = (db: DB, emailClient: EmailClient) => ({
  async chargeCustomer(orderId: string, amount: number): Promise<string> {
    const receiptId = await db.processPayment(orderId, amount);
    return receiptId;
  },

  async sendReceipt(email: string, receiptId: string): Promise<void> {
    await emailClient.send(email, 'Payment Receipt', receiptId);
  },
});
// @@@SNIPEND
