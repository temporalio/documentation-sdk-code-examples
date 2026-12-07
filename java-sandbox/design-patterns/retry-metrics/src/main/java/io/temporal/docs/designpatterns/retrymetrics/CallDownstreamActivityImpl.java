package io.temporal.docs.designpatterns.retrymetrics;

// @@@SNIPSTART java-pattern-retry-metrics-activity
import io.temporal.activity.Activity;
import io.temporal.activity.ActivityExecutionContext;

public class CallDownstreamActivityImpl implements CallDownstreamActivity {
  private static final int ALERT_THRESHOLD = 5;
  private final DownstreamService downstream;

  public CallDownstreamActivityImpl(DownstreamService downstream) {
    this.downstream = downstream;
  }

  @Override
  public String callDownstreamService(String endpoint) {
    ActivityExecutionContext ctx = Activity.getExecutionContext();

    if (ctx.getInfo().getAttempt() > ALERT_THRESHOLD) {
      ctx.getMetricsScope().counter("HighActivityErrorCount").inc(1);
    }

    // Attempt the actual work — throws on failure, triggering a retry
    return downstream.call(endpoint).getData();
  }
}
// @@@SNIPEND
