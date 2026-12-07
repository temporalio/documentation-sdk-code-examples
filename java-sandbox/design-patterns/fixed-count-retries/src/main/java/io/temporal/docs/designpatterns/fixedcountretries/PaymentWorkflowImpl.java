package io.temporal.docs.designpatterns.fixedcountretries;

// @@@SNIPSTART java-pattern-fixed-count-retries-capped
import io.temporal.activity.ActivityOptions;
import io.temporal.api.enums.v1.RetryState;
import io.temporal.common.RetryOptions;
import io.temporal.failure.ActivityFailure;
import io.temporal.workflow.Workflow;
import java.time.Duration;

public class PaymentWorkflowImpl implements PaymentWorkflow {
  private final PaymentActivities activities =
      Workflow.newActivityStub(
          PaymentActivities.class,
          ActivityOptions.newBuilder()
              .setStartToCloseTimeout(Duration.ofSeconds(10))
              .setRetryOptions(RetryOptions.newBuilder().setMaximumAttempts(3).build())
              .build());

  @Override
  public String run(String orderId) {
    try {
      return activities.chargePaymentApi(orderId);
    } catch (ActivityFailure e) {
      if (e.getRetryState() == RetryState.RETRY_STATE_MAXIMUM_ATTEMPTS_REACHED) {
        // All retries exhausted — handle the failure here.
        // Options: alert on-call, trigger a compensation activity, or escalate to a human.
        Workflow.getLogger(getClass())
            .error("Payment failed: all 3 attempts exhausted: " + orderId, e);
      }
      throw e;
    }
  }
}
// @@@SNIPEND
