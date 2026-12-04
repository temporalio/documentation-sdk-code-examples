package io.temporal.docs.designpatterns.childworkflows;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface AsyncParentWorkflow {
  /** Starts a Child Workflow and returns its Workflow ID without waiting for it to complete. */
  @WorkflowMethod
  String execute(String input);
}
