package io.temporal.docs.designpatterns.delayedstart;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

// @@@SNIPSTART java-pattern-delayed-start-notification-interface
@WorkflowInterface
public interface NotificationWorkflow {
  @WorkflowMethod
  void sendNotification(String message);
}
// @@@SNIPEND
