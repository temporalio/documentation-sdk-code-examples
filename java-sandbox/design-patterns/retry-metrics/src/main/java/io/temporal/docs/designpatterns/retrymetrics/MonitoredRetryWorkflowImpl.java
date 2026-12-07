package io.temporal.docs.designpatterns.retrymetrics;

import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;

// @@@SNIPSTART java-pattern-retry-metrics-workflow
public class MonitoredRetryWorkflowImpl implements MonitoredRetryWorkflow {
  private final CallDownstreamActivity activities =
      Workflow.newActivityStub(
          CallDownstreamActivity.class,
          ActivityOptions.newBuilder()
              .setStartToCloseTimeout(Duration.ofSeconds(30))
              .setRetryOptions(
                  RetryOptions.newBuilder()
                      .setInitialInterval(Duration.ofSeconds(5))
                      .setBackoffCoefficient(2.0)
                      .setMaximumInterval(Duration.ofMinutes(5))
                      // No setMaximumAttempts — retries indefinitely until success
                      .build())
              .build());

  @Override
  public String run(String endpoint) {
    return activities.callDownstreamService(endpoint);
  }
}
// @@@SNIPEND
