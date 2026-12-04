package io.temporal.docs.designpatterns.childworkflows;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface ConditionalParentWorkflow {
  @WorkflowMethod
  String execute(Order order);
}
