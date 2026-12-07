package io.temporal.docs.designpatterns.fixedwalltimeretries;

import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;

/** Authorizes within 30 seconds, with no per-attempt timeout. */
public class ShortSlaPaymentAuthWorkflowImpl implements ShortSlaPaymentAuthWorkflow {
  private final PaymentActivities activities =
      Workflow.newActivityStub(
          PaymentActivities.class,
          // @@@SNIPSTART java-pattern-fixed-wall-time-retries-short-sla
          ActivityOptions.newBuilder()
              .setScheduleToCloseTimeout(Duration.ofSeconds(30))
              .setRetryOptions(
                  RetryOptions.newBuilder()
                      .setInitialInterval(Duration.ofSeconds(3))
                      .setBackoffCoefficient(1.5)
                      .build())
              .build()
          // @@@SNIPEND
          );

  @Override
  public String run(String transactionId) {
    return activities.authorizeTransaction(transactionId);
  }
}
