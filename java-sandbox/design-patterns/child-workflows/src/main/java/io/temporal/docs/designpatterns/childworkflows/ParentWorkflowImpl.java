package io.temporal.docs.designpatterns.childworkflows;

import io.temporal.docs.designpatterns.childworkflows.ChildWorkflows.ChildWorkflow;
import io.temporal.workflow.Workflow;

// @@@SNIPSTART java-pattern-child-workflows-sync
public class ParentWorkflowImpl implements ParentWorkflow {
  @Override
  public String execute(String input) {
    ChildWorkflow child = Workflow.newChildWorkflowStub(ChildWorkflow.class);

    // Synchronous call - blocks until child completes
    String result = child.processData(input);

    return "Parent received: " + result;
  }
}
// @@@SNIPEND
