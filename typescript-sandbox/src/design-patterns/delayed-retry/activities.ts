// @@@SNIPSTART typescript-pattern-delayed-retry-rate-limited
import { ApplicationFailure } from '@temporalio/activity';

export async function callApi(endpoint: string): Promise<string> {
  const response = await fetch(endpoint);

  if (response.status === 429) {
    const retryAfterHeader = response.headers.get('Retry-After');
    const retryAfterSeconds = retryAfterHeader != null ? parseInt(retryAfterHeader, 10) : undefined;
    throw ApplicationFailure.create({
      message:
        retryAfterSeconds != null
          ? `Rate limited — retrying after ${retryAfterSeconds}s`
          : 'Rate limited — retrying per RetryPolicy',
      type: 'RateLimitError',
      // Only override the interval when the header is present; fall back to RetryPolicy otherwise
      nextRetryDelay: retryAfterSeconds != null ? `${retryAfterSeconds}s` : undefined,
    });
  }

  return response.text();
}
// @@@SNIPEND
