package io.temporal.docs.designpatterns.continueasnew;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

// @@@SNIPSTART java-pattern-continue-as-new-batch-interface
@WorkflowInterface
public interface DataProcessorWorkflow {
  @WorkflowMethod
  int processData(String cursor, int totalProcessed);
}
// @@@SNIPEND
