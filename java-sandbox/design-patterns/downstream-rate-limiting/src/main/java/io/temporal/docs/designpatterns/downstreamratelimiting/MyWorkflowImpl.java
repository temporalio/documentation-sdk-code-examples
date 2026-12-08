package io.temporal.docs.designpatterns.downstreamratelimiting;

// @@@SNIPSTART java-pattern-downstream-rate-limiting-workflow
import io.temporal.activity.ActivityOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;

public class MyWorkflowImpl implements MyWorkflow {
  private final RateLimitedActivities rateLimitedActivities =
      Workflow.newActivityStub(
          RateLimitedActivities.class,
          ActivityOptions.newBuilder()
              .setTaskQueue("rate-limited-tq")
              .setStartToCloseTimeout(Duration.ofSeconds(30))
              .build());

  @Override
  public String run(String input) {
    return rateLimitedActivities.callApi(input);
  }
}
// @@@SNIPEND
