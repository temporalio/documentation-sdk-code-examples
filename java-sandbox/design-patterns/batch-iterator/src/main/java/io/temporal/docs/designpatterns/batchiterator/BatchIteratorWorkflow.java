package io.temporal.docs.designpatterns.batchiterator;

// @@@SNIPSTART java-pattern-batch-iterator-interface
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface BatchIteratorWorkflow {
  @WorkflowMethod
  int run(int offset, int totalProcessed);
}
// @@@SNIPEND
