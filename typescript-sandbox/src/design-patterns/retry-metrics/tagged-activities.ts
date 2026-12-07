import { Context } from '@temporalio/activity';
import { ALERT_THRESHOLD } from './activities';
import { downstream } from './downstream';

// callDownstreamService, with tags on the metric.
export async function callDownstreamServiceWithTags(endpoint: string): Promise<string> {
  const ctx = Context.current();

  // @@@SNIPSTART typescript-pattern-retry-metrics-tags
  if (ctx.info.attempt > ALERT_THRESHOLD) {
    ctx.metricMeter
      .createCounter('high_activity_error_count')
      .add(1, { activity_type: ctx.info.activityType, endpoint });
  }
  // @@@SNIPEND

  const response = await downstream.call(endpoint);
  return response.data;
}
