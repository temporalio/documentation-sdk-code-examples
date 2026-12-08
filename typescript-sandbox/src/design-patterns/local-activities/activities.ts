import { ApplicationFailure } from '@temporalio/activity';
import type { Transaction, TransactionRequest } from './shared';

export async function validateTransaction(req: TransactionRequest): Promise<Transaction> {
  if (req.amount <= 0) {
    throw ApplicationFailure.nonRetryable('Amount must be positive');
  }
  return { id: req.id, amount: req.amount, status: 'validated' };
}

export async function reserveFunds(tx: Transaction): Promise<Transaction> {
  return { ...tx, status: 'reserved' };
}

export async function settleTransaction(tx: Transaction): Promise<Transaction> {
  return { ...tx, status: 'settled' };
}
