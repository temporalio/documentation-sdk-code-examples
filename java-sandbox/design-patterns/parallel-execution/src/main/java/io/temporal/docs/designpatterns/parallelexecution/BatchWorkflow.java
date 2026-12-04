package io.temporal.docs.designpatterns.parallelexecution;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;
import java.util.List;

@WorkflowInterface
public interface BatchWorkflow {
  @WorkflowMethod
  BatchResult processBatch(List<String> items, int maxParallel);
}
