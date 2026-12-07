package io.temporal.docs.designpatterns.delayedretry;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface ApiWorkflow {
  @WorkflowMethod
  String run(String endpoint);
}
