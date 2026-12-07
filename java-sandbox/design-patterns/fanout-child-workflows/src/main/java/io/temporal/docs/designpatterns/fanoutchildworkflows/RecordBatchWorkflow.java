package io.temporal.docs.designpatterns.fanoutchildworkflows;

// @@@SNIPSTART java-pattern-fanout-child-workflows-child-interface
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface RecordBatchWorkflow {
  @WorkflowMethod
  int run(int offset, int length);
}
// @@@SNIPEND
