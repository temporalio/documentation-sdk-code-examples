package io.temporal.docs.designpatterns.retrymetrics;

import io.temporal.activity.Activity;
import io.temporal.activity.ActivityExecutionContext;
import java.util.Map;

/** CallDownstreamActivityImpl, with tags on the metric. */
public class TaggedCallDownstreamActivityImpl implements CallDownstreamActivity {
  private static final int ALERT_THRESHOLD = 5;
  private final DownstreamService downstream;

  public TaggedCallDownstreamActivityImpl(DownstreamService downstream) {
    this.downstream = downstream;
  }

  @Override
  public String callDownstreamService(String endpoint) {
    ActivityExecutionContext ctx = Activity.getExecutionContext();

    // @@@SNIPSTART java-pattern-retry-metrics-tags
    if (ctx.getInfo().getAttempt() > ALERT_THRESHOLD) {
      ctx.getMetricsScope()
          .tagged(Map.of("activity_type", ctx.getInfo().getActivityType(), "endpoint", endpoint))
          .counter("HighActivityErrorCount")
          .inc(1);
    }
    // @@@SNIPEND

    return downstream.call(endpoint).getData();
  }
}
