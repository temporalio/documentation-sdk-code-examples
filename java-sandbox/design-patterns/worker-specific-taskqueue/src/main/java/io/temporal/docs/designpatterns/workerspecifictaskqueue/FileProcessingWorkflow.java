package io.temporal.docs.designpatterns.workerspecifictaskqueue;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface FileProcessingWorkflow {
  @WorkflowMethod
  void processFile(String source, String destination);
}
