package io.temporal.docs.designpatterns.updatabletimer;

import io.temporal.workflow.QueryMethod;
import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

// @@@SNIPSTART java-pattern-updatable-timer-approval-interface
@WorkflowInterface
public interface ApprovalWorkflow {
  @WorkflowMethod
  String execute(long approvalDeadline);

  @SignalMethod
  void approve();

  @QueryMethod
  String getStatus();
}
// @@@SNIPEND
