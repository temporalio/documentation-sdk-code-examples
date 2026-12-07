package io.temporal.docs.designpatterns.pickfirst;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface PickFirstWorkflow {
  @WorkflowMethod
  String pickFirst();
}
