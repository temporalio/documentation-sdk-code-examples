// @@@SNIPSTART typescript-pattern-delayed-retry-attempt-proportional
import { ApplicationFailure, activityInfo } from '@temporalio/activity';
import { downstreamService } from './services';

export async function process(input: string): Promise<string> {
  const { attempt } = activityInfo();

  try {
    return await downstreamService.call(input);
  } catch (e) {
    // Custom delay: 3 seconds × attempt number (3s, 6s, 9s, …)
    throw ApplicationFailure.create({
      message: `Service unavailable on attempt ${attempt}`,
      type: 'ServiceUnavailable',
      cause: e as Error,
      nextRetryDelay: `${3 * attempt}s`,
    });
  }
}
// @@@SNIPEND
