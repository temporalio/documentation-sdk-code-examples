package io.temporal.docs.designpatterns.parallelexecution;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;
import java.util.List;

// @@@SNIPSTART java-pattern-parallel-execution-basic-interface
@WorkflowInterface
public interface ParallelWorkflow {
  @WorkflowMethod
  List<String> processInParallel(List<String> items);
}
// @@@SNIPEND
