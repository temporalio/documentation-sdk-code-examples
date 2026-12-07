package io.temporal.docs.designpatterns.slidingwindow;

// @@@SNIPSTART java-pattern-sliding-window-child-interface
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

/** Child Workflow: processes one record and signals the parent on completion. */
@WorkflowInterface
public interface RecordProcessorWorkflow {
  @WorkflowMethod
  void run(String recordId);
}
// @@@SNIPEND
