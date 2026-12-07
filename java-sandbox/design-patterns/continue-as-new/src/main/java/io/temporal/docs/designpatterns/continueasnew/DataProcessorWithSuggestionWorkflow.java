package io.temporal.docs.designpatterns.continueasnew;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface DataProcessorWithSuggestionWorkflow {
  @WorkflowMethod
  int processData(String cursor, int totalProcessed);
}
