package io.temporal.docs.designpatterns.nonretryableerrors;

import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.failure.ActivityFailure;
import io.temporal.failure.ApplicationFailure;
import io.temporal.workflow.Workflow;
import java.time.Duration;

public class OrderWorkflowImpl implements OrderWorkflow {
  // @@@SNIPSTART java-pattern-non-retryable-errors-policy-workflow
  private final ProcessOrderActivity activities =
      Workflow.newActivityStub(
          ProcessOrderActivity.class,
          ActivityOptions.newBuilder()
              .setStartToCloseTimeout(Duration.ofSeconds(10))
              .setRetryOptions(
                  RetryOptions.newBuilder()
                      .setDoNotRetry("OrderNotFoundError", "ValidationError")
                      .build())
              .build());
  // @@@SNIPEND

  @Override
  public String run(String orderId) {
    // @@@SNIPSTART java-pattern-non-retryable-errors-handling
    try {
      return activities.processOrder(orderId);
    } catch (ActivityFailure e) {
      if (e.getCause() instanceof ApplicationFailure appFailure) {
        switch (appFailure.getType()) {
          case "ValidationError" -> {
            return "Order rejected: " + appFailure.getOriginalMessage();
          }
          case "OrderNotFoundError" -> {
            return "Order not found: " + appFailure.getOriginalMessage();
          }
          default -> {}
        }
      }
      throw e;
    }
    // @@@SNIPEND
  }
}
