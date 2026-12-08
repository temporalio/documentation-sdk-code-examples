import { ApplicationFailure } from '@temporalio/activity';
import { randomUUID } from 'crypto';
import type { Transaction, TransactionRequest } from './shared';

export async function validateTransaction(req: TransactionRequest): Promise<Transaction> {
  if (req.amount <= 0) {
    throw ApplicationFailure.nonRetryable(`invalid amount: ${req.amount}`, 'InvalidAmount');
  }
  return { id: `tx-${randomUUID()}`, amount: req.amount, currency: req.currency, status: 'VALIDATED' };
}

export async function settleTransaction(tx: Transaction): Promise<Transaction> {
  return { ...tx, status: 'SETTLED' };
}
