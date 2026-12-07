// Calls a paid payment API. Each attempt costs money.
export async function chargePaymentApi(orderId: string): Promise<string> {
  return `Charged order ${orderId}`;
}

// Sends an email. A second attempt would send a duplicate.
export async function sendWelcomeEmail(userId: string): Promise<string> {
  return `Welcome email sent to ${userId}`;
}
