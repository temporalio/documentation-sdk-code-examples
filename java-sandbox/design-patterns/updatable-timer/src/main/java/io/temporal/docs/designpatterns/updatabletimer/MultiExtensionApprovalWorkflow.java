package io.temporal.docs.designpatterns.updatabletimer;

import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

// @@@SNIPSTART java-pattern-updatable-timer-multi-extension-interface
@WorkflowInterface
public interface MultiExtensionApprovalWorkflow {
  @WorkflowMethod
  String execute(long initialDeadline);

  @SignalMethod
  void extendDeadline(long newDeadline);

  @SignalMethod
  void approve();
}
// @@@SNIPEND
