import { ApplicationFailure } from '@temporalio/activity';

// Items that start with "invalid" fail without retrying, so the error-handling
// example has a failure to report.
export async function process(item: string): Promise<string> {
  if (item.startsWith('invalid')) {
    throw ApplicationFailure.nonRetryable(`cannot process ${item}`, 'InvalidItem');
  }
  return `processed ${item}`;
}
