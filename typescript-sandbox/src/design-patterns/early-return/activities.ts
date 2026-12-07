import { ApplicationFailure } from '@temporalio/activity';
import { randomUUID } from 'crypto';
import type { Transaction, TransactionRequest } from './shared';

// How long the completion step takes, so callers can see the early return.
export const COMPLETION_MS = 2000;

// Validates the request and reserves a transaction ID.
export async function initTransaction(request: TransactionRequest): Promise<Transaction> {
  if (request.amount <= 0) {
    throw ApplicationFailure.nonRetryable(`invalid amount: ${request.amount}`, 'InvalidAmount');
  }
  return { id: `tx-${randomUUID()}`, status: 'INITIALIZED' };
}

export async function completeTransaction(_tx: Transaction): Promise<void> {
  await new Promise((resolve) => setTimeout(resolve, COMPLETION_MS));
}

export async function cancelTransaction(_tx: Transaction | undefined): Promise<void> {}
