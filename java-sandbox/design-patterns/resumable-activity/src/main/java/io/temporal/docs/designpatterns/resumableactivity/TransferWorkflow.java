package io.temporal.docs.designpatterns.resumableactivity;

// @@@SNIPSTART java-pattern-resumable-activity-workflow-interface
import io.temporal.workflow.QueryMethod;
import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface TransferWorkflow {
  @WorkflowMethod
  String run(TransferInput input);

  @SignalMethod
  void retryWithCorrection(String correctedAccount);

  @SignalMethod
  void approve(boolean approved);

  @QueryMethod
  String getStatus();
}
// @@@SNIPEND
