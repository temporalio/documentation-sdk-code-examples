package io.temporal.docs.designpatterns.approval;

import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;
import java.time.Duration;

@WorkflowInterface
public interface EscalatingApprovalWorkflow {
  @WorkflowMethod
  String execute(String requestId, Duration initialTimeout);

  @SignalMethod
  void submitApproval(ApprovalData data);
}
