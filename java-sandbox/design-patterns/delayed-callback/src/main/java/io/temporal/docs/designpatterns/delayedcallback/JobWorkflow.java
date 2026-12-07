package io.temporal.docs.designpatterns.delayedcallback;

import io.temporal.activity.ActivityOptions;
import io.temporal.workflow.Workflow;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;
import java.time.Duration;

/** Runs submitJob and returns whatever the callback completes it with. */
@WorkflowInterface
public interface JobWorkflow {
  @WorkflowMethod
  String run(Shared.JobInput input);

  final class Impl implements JobWorkflow {
    private final AsyncJobActivity activity =
        Workflow.newActivityStub(
            AsyncJobActivity.class,
            ActivityOptions.newBuilder().setStartToCloseTimeout(Duration.ofHours(1)).build());

    @Override
    public String run(Shared.JobInput input) {
      return activity.submitJob(input);
    }
  }
}
