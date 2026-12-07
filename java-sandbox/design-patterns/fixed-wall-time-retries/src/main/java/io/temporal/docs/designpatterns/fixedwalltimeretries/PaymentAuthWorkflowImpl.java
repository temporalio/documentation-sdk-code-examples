package io.temporal.docs.designpatterns.fixedwalltimeretries;

// @@@SNIPSTART java-pattern-fixed-wall-time-retries-sla
import io.temporal.activity.ActivityOptions;
import io.temporal.api.enums.v1.RetryState;
import io.temporal.common.RetryOptions;
import io.temporal.failure.ActivityFailure;
import io.temporal.workflow.Workflow;
import java.time.Duration;

public class PaymentAuthWorkflowImpl implements PaymentAuthWorkflow {
  private final PaymentActivities activities =
      Workflow.newActivityStub(
          PaymentActivities.class,
          ActivityOptions.newBuilder()
              .setScheduleToCloseTimeout(Duration.ofMinutes(2)) // total budget
              .setStartToCloseTimeout(Duration.ofSeconds(30)) // per attempt
              .setRetryOptions(
                  RetryOptions.newBuilder()
                      .setInitialInterval(Duration.ofSeconds(5))
                      .setBackoffCoefficient(1.5)
                      .setMaximumInterval(Duration.ofSeconds(30))
                      .build())
              .build());

  @Override
  public String run(String transactionId) {
    try {
      return activities.authorizeTransaction(transactionId);
    } catch (ActivityFailure e) {
      // RETRY_STATE_TIMEOUT means the budget ran out, whether an attempt was still
      // running or the next retry couldn't start in time. Only the first case has
      // a schedule-to-close TimeoutFailure as its cause.
      if (e.getRetryState() == RetryState.RETRY_STATE_TIMEOUT) {
        Workflow.getLogger(getClass())
            .error("Authorization failed — 2-minute SLA breached: " + transactionId, e);
      }
      throw e;
    }
  }
}
// @@@SNIPEND
