package io.temporal.docs.designpatterns.parallelexecution;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;
import java.util.List;

@WorkflowInterface
public interface ResilientParallelWorkflow {
  @WorkflowMethod
  ProcessingReport processWithErrorHandling(List<String> items);
}
