package io.temporal.docs.designpatterns.fastslowretries;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface FastSlowRetryWorkflow {
  @WorkflowMethod
  String run(String request);
}
