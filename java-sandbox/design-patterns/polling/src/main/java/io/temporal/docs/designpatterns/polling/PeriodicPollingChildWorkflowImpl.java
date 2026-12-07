package io.temporal.docs.designpatterns.polling;

import io.temporal.activity.ActivityOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;

// @@@SNIPSTART java-pattern-polling-periodic-child
public class PeriodicPollingChildWorkflowImpl implements PollingChildWorkflow {
  @Override
  public String exec(int pollingIntervalInSeconds) {
    ActivityOptions options =
        ActivityOptions.newBuilder().setStartToCloseTimeout(Duration.ofSeconds(10)).build();

    PollingActivities activities = Workflow.newActivityStub(PollingActivities.class, options);

    int maxAttempts = 10;
    for (int i = 0; i < maxAttempts; i++) {
      String result = activities.doPoll();

      if (result.equals("COMPLETED")) {
        return result;
      }

      Workflow.sleep(Duration.ofSeconds(pollingIntervalInSeconds));
    }

    // Continue-as-new to prevent unbounded history
    PollingChildWorkflow continueAsNew = Workflow.newContinueAsNewStub(PollingChildWorkflow.class);
    continueAsNew.exec(pollingIntervalInSeconds);
    return null;
  }
}
// @@@SNIPEND
