package io.temporal.docs.designpatterns.retrymetrics;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface MonitoredRetryWorkflow {
  @WorkflowMethod
  String run(String endpoint);
}
