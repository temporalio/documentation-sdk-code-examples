package io.temporal.docs.designpatterns.childworkflows;

import io.temporal.api.enums.v1.ParentClosePolicy;
import io.temporal.docs.designpatterns.childworkflows.ChildWorkflows.LongRunningChildWorkflow;
import io.temporal.workflow.Async;
import io.temporal.workflow.ChildWorkflowOptions;
import io.temporal.workflow.Workflow;

// @@@SNIPSTART java-pattern-child-workflows-fire-and-forget
public class FireAndForgetParentWorkflowImpl implements FireAndForgetParentWorkflow {
  @Override
  public void execute(String data) {
    ChildWorkflowOptions options = ChildWorkflowOptions.newBuilder()
        .setParentClosePolicy(ParentClosePolicy.PARENT_CLOSE_POLICY_ABANDON)
        .build();

    LongRunningChildWorkflow child =
        Workflow.newChildWorkflowStub(LongRunningChildWorkflow.class, options);

    // Start child and don't wait for completion
    Async.function(child::longRunningProcess, data);

    // Wait for child to start before parent completes
    Workflow.getWorkflowExecution(child).get();

    // Parent completes, child continues independently
  }
}
// @@@SNIPEND
