package io.temporal.docs.designpatterns.saga;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface OpenAccountWorkflow {
  @WorkflowMethod
  String openAccount(OpenAccountRequest req);
}
