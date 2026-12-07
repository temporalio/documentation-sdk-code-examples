// @@@SNIPSTART typescript-pattern-resumable-activity-activity
import { ApplicationFailure } from '@temporalio/activity';
import { accountService, paymentService } from './services';
import type { TransferInput } from './workflows';

export async function executeTransfer(transfer: TransferInput): Promise<string> {
  // Non-retryable: bad account number requires a human correction, not a retry.
  const accountExists = await accountService.exists(transfer.toAccount);
  if (!accountExists) {
    throw ApplicationFailure.nonRetryable(`Account ${transfer.toAccount} not found`, 'AccountNotFoundError');
  }
  // Other exceptions propagate as retryable so the RetryPolicy handles them.
  return paymentService.transfer(transfer.fromAccount, transfer.toAccount, transfer.amount);
}
// @@@SNIPEND
