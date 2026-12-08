import type { DB, EmailClient } from './activities';

export interface PaymentAPI {
  charge(orderId: string, amount: number): Promise<string>;
}

/** Keeps payments in memory instead of a database. */
export class InMemoryDB implements DB {
  readonly payments: [string, number][] = [];

  async processPayment(orderId: string, amount: number): Promise<string> {
    this.payments.push([orderId, amount]);
    return `receipt-${orderId}`;
  }
}

/** Records messages instead of sending them. */
export class InMemoryEmailClient implements EmailClient {
  readonly sent: [string, string, string][] = [];

  async send(to: string, subject: string, body: string): Promise<void> {
    this.sent.push([to, subject, body]);
  }
}

/** Counts its calls and fails every call while `down` is set. */
export class FakePaymentAPI implements PaymentAPI {
  calls = 0;

  constructor(public down = false) {}

  async charge(orderId: string, _amount: number): Promise<string> {
    this.calls++;
    if (this.down) {
      throw new Error('payment API unavailable');
    }
    return `charge-${orderId}`;
  }
}
