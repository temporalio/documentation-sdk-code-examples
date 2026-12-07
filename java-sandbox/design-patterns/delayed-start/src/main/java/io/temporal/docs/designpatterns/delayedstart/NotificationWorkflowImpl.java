package io.temporal.docs.designpatterns.delayedstart;

import io.temporal.workflow.Workflow;

// @@@SNIPSTART java-pattern-delayed-start-notification-workflow
public class NotificationWorkflowImpl implements NotificationWorkflow {
  @Override
  public void sendNotification(String message) {
    Workflow.getLogger(NotificationWorkflowImpl.class).info("Sending notification: " + message);
  }
}
// @@@SNIPEND
