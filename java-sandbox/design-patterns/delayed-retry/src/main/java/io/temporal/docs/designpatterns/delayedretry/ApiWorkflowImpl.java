package io.temporal.docs.designpatterns.delayedretry;

import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;

// @@@SNIPSTART java-pattern-delayed-retry-workflow
public class ApiWorkflowImpl implements ApiWorkflow {
  private final RateLimitedActivity activities =
      Workflow.newActivityStub(
          RateLimitedActivity.class,
          ActivityOptions.newBuilder()
              .setStartToCloseTimeout(Duration.ofSeconds(10))
              .setRetryOptions(
                  RetryOptions.newBuilder()
                      .setInitialInterval(Duration.ofSeconds(1))
                      .setBackoffCoefficient(2.0)
                      .setMaximumAttempts(10)
                      .build())
              .build());

  @Override
  public String run(String endpoint) {
    return activities.callApi(endpoint);
  }
}
// @@@SNIPEND
