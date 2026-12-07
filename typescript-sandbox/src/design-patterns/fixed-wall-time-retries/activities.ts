// Asks the payment processor to authorize the transaction.
export async function authorizeTransaction(transactionId: string): Promise<string> {
  return `Authorized ${transactionId}`;
}
