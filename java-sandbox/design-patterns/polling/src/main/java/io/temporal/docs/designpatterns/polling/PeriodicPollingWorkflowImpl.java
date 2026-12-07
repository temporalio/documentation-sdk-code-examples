package io.temporal.docs.designpatterns.polling;

import io.temporal.workflow.ChildWorkflowOptions;
import io.temporal.workflow.Workflow;

// @@@SNIPSTART java-pattern-polling-periodic-parent
public class PeriodicPollingWorkflowImpl implements PollingWorkflow {
  @Override
  public String exec() {
    PollingChildWorkflow childWorkflow =
        Workflow.newChildWorkflowStub(
            PollingChildWorkflow.class,
            ChildWorkflowOptions.newBuilder().setWorkflowId("ChildWorkflowPoll").build());

    return childWorkflow.exec(5);
  }
}
// @@@SNIPEND
