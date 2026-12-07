package io.temporal.docs.designpatterns.delayedretry;

import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.Workflow;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;
import java.time.Duration;

/** Runs process with the same RetryOptions as ApiWorkflow. */
@WorkflowInterface
public interface ProcessWorkflow {
  @WorkflowMethod
  String run(String input);

  class Impl implements ProcessWorkflow {
    private final BackoffActivity activities =
        Workflow.newActivityStub(
            BackoffActivity.class,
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
    public String run(String input) {
      return activities.process(input);
    }
  }
}
