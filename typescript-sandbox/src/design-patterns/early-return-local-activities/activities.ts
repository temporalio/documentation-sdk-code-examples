import { ApplicationFailure } from '@temporalio/activity';
import { randomUUID } from 'crypto';
import { setTimeout as sleep } from 'timers/promises';
import type { Transaction, TransactionRequest } from './shared';

// Milliseconds the settlement step takes, so callers can see the early return.
export const COMPLETION_MS = 2000;

export async function validateTransaction(req: TransactionRequest): Promise<Transaction> {
  if (req.amount <= 0) {
    throw ApplicationFailure.nonRetryable(`invalid amount: ${req.amount}`, 'InvalidAmount');
  }
  return { id: `tx-${randomUUID()}`, amount: req.amount, currency: req.currency, status: 'VALIDATED' };
}

/** Opens the transaction in the ledger for its currency. */
export async function initTransaction(tx: Transaction): Promise<Transaction> {
  if (tx.currency !== 'USD' && tx.currency !== 'EUR') {
    throw ApplicationFailure.nonRetryable(`no ledger for currency ${tx.currency}`, 'UnsupportedCurrency');
  }
  return { ...tx, status: 'INITIALIZED' };
}

/** Settles the transaction with slow external systems. */
export async function completeTransaction(_tx: Transaction): Promise<void> {
  await sleep(COMPLETION_MS);
}

/** Releases anything Phase 1 set up for the transaction. */
export async function cancelTransaction(_tx: Transaction): Promise<void> {}
