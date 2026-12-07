import { randomUUID } from 'crypto';

// Stand-ins for the account and payment services. Accounts whose number starts
// with "invalid" don't exist.
export const accountService = {
  async exists(account: string): Promise<boolean> {
    return !account.startsWith('invalid');
  },
};

export const paymentService = {
  async transfer(_fromAccount: string, _toAccount: string, _amount: number): Promise<string> {
    return `tx-${randomUUID()}`;
  },
};
