package io.temporal.docs.designpatterns.approval;

import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;
import java.time.Duration;

@WorkflowInterface
public interface MultiLevelApprovalWorkflow {
  @WorkflowMethod
  String execute(String requestId, Duration timeoutPerLevel);

  @SignalMethod
  void submitApproval(MultiLevelApprovalData data);
}
