// @@@SNIPSTART typescript-pattern-retry-metrics-activity
import { Context } from '@temporalio/activity';
import { downstream } from './downstream';

export const ALERT_THRESHOLD = 5;

export async function callDownstreamService(endpoint: string): Promise<string> {
  const ctx = Context.current();

  if (ctx.info.attempt > ALERT_THRESHOLD) {
    ctx.metricMeter.createCounter('high_activity_error_count').add(1);
  }

  // Attempt the actual work — throws on failure, triggering a retry
  const response = await downstream.call(endpoint);
  return response.data;
}
// @@@SNIPEND
