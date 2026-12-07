// @@@SNIPSTART typescript-pattern-polling-infrequent-activity
import { ApplicationFailure } from '@temporalio/activity';
import { externalService } from '../external-service';

export async function doPoll(): Promise<string> {
  const result = await externalService.checkStatus();

  if (result !== 'COMPLETED') {
    throw ApplicationFailure.retryable('Service not ready, will retry');
  }

  return result;
}
// @@@SNIPEND
