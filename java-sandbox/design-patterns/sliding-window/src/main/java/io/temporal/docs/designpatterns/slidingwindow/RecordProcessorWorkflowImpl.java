package io.temporal.docs.designpatterns.slidingwindow;

// @@@SNIPSTART java-pattern-sliding-window-child
import io.temporal.activity.ActivityOptions;
import io.temporal.failure.ApplicationFailure;
import io.temporal.workflow.ExternalWorkflowStub;
import io.temporal.workflow.Workflow;
import java.time.Duration;

public class RecordProcessorWorkflowImpl implements RecordProcessorWorkflow {
  private final Activities activities =
      Workflow.newActivityStub(
          Activities.class,
          ActivityOptions.newBuilder().setStartToCloseTimeout(Duration.ofSeconds(30)).build());

  @Override
  public void run(String recordId) {
    activities.processRecord(recordId);

    // Read the parent's Workflow ID from context. It is stable across the parent's
    // Continue-as-New runs, so signaling by Workflow ID always reaches the current
    // run. Ignore the not-found error: the parent may have already closed.
    String parentWorkflowId = Workflow.getInfo().getParentWorkflowId().orElseThrow();
    ExternalWorkflowStub parent = Workflow.newUntypedExternalWorkflowStub(parentWorkflowId);
    try {
      parent.signal(Shared.COMPLETION_SIGNAL, recordId);
    } catch (ApplicationFailure e) {
      if (!"SIGNAL_EXTERNAL_WORKFLOW_EXECUTION_FAILED_CAUSE_EXTERNAL_WORKFLOW_EXECUTION_NOT_FOUND"
          .equals(e.getType())) {
        throw e;
      }
    }
  }
}
// @@@SNIPEND
