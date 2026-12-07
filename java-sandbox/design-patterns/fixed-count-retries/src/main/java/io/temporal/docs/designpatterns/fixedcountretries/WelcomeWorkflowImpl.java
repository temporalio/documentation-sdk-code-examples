package io.temporal.docs.designpatterns.fixedcountretries;

import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;

/** Sends one welcome email and never retries it. */
public class WelcomeWorkflowImpl implements WelcomeWorkflow {
  private final PaymentActivities activities =
      Workflow.newActivityStub(
          PaymentActivities.class,
          // @@@SNIPSTART java-pattern-fixed-count-retries-disabled
          ActivityOptions.newBuilder()
              .setStartToCloseTimeout(Duration.ofSeconds(10))
              .setRetryOptions(RetryOptions.newBuilder().setMaximumAttempts(1).build())
              .build()
          // @@@SNIPEND
          );

  @Override
  public String run(String userId) {
    return activities.sendWelcomeEmail(userId);
  }
}
