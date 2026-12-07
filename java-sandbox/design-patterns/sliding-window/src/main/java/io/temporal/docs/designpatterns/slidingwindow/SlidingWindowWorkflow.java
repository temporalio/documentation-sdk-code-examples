package io.temporal.docs.designpatterns.slidingwindow;

// @@@SNIPSTART java-pattern-sliding-window-parent-interface
import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

/** Parent Workflow: maintains a fixed window of concurrent Child Workflows. */
@WorkflowInterface
public interface SlidingWindowWorkflow {
  @WorkflowMethod
  int run(SlidingWindowInput input);

  @SignalMethod(name = Shared.COMPLETION_SIGNAL)
  void recordCompleted(String recordId);
}
// @@@SNIPEND
