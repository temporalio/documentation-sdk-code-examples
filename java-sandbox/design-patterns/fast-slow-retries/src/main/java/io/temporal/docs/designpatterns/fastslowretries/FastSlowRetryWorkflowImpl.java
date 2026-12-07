package io.temporal.docs.designpatterns.fastslowretries;

// @@@SNIPSTART java-pattern-fast-slow-retries-workflow
import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.failure.ActivityFailure;
import io.temporal.workflow.Workflow;
import java.time.Duration;

public class FastSlowRetryWorkflowImpl implements FastSlowRetryWorkflow {
  @Override
  public String run(String request) {
    // Phase 1: fast retries
    DownstreamActivities fastActivities =
        Workflow.newActivityStub(
            DownstreamActivities.class,
            ActivityOptions.newBuilder()
                .setStartToCloseTimeout(Duration.ofSeconds(30))
                .setRetryOptions(
                    RetryOptions.newBuilder()
                        .setInitialInterval(Duration.ofSeconds(1))
                        .setBackoffCoefficient(1.5)
                        .setMaximumInterval(Duration.ofSeconds(30))
                        .setMaximumAttempts(10)
                        .build())
                .build());

    try {
      return fastActivities.callDownstream(request);
    } catch (ActivityFailure e) {
      Workflow.getLogger(getClass())
          .warn("Fast retries exhausted — switching to slow retry phase: " + request);

      // Phase 2: slow retries
      DownstreamActivities slowActivities =
          Workflow.newActivityStub(
              DownstreamActivities.class,
              ActivityOptions.newBuilder()
                  .setStartToCloseTimeout(Duration.ofSeconds(30))
                  .setRetryOptions(
                      RetryOptions.newBuilder()
                          .setInitialInterval(Duration.ofMinutes(5))
                          .setBackoffCoefficient(1.0)
                          // setMaximumAttempts not set — defaults to unlimited
                          .build())
                  .build());

      return slowActivities.callDownstream(request);
    }
  }
}
// @@@SNIPEND
