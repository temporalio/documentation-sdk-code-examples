package io.temporal.docs.designpatterns.fanoutchildworkflows;

// @@@SNIPSTART java-pattern-fanout-child-workflows-parent-interface
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface FanOutWorkflow {
  @WorkflowMethod
  int run(int totalRecords, int chunkSize);
}
// @@@SNIPEND
