package io.temporal.docs.designpatterns.childworkflows;

import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.api.enums.v1.ParentClosePolicy;
import io.temporal.docs.designpatterns.childworkflows.ChildWorkflows.ChildWorkflow;
import io.temporal.workflow.Async;
import io.temporal.workflow.ChildWorkflowOptions;
import io.temporal.workflow.Promise;
import io.temporal.workflow.Workflow;

// @@@SNIPSTART java-pattern-child-workflows-async
public class AsyncParentWorkflowImpl implements AsyncParentWorkflow {
  @Override
  public String execute(String input) {
    ChildWorkflowOptions options = ChildWorkflowOptions.newBuilder()
        .setWorkflowId("child-" + Workflow.randomUUID())
        .setParentClosePolicy(ParentClosePolicy.PARENT_CLOSE_POLICY_ABANDON)
        .build();

    ChildWorkflow child = Workflow.newChildWorkflowStub(ChildWorkflow.class, options);

    Async.function(child::processData, input);

    Promise<WorkflowExecution> childExecution = Workflow.getWorkflowExecution(child);
    return childExecution.get().getWorkflowId();
  }
}
// @@@SNIPEND
