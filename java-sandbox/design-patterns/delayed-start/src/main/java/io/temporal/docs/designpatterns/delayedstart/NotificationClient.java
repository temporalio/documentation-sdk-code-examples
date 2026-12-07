package io.temporal.docs.designpatterns.delayedstart;

import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import java.time.Duration;

// @@@SNIPSTART java-pattern-delayed-start-notification-client
public class NotificationClient {
  public static WorkflowExecution scheduleNotification(WorkflowClient client) {
    NotificationWorkflow workflow =
        client.newWorkflowStub(
            NotificationWorkflow.class,
            WorkflowOptions.newBuilder()
                .setTaskQueue(DelayedStartClient.TASK_QUEUE)
                .setStartDelay(Duration.ofHours(1))
                .build());

    return WorkflowClient.start(workflow::sendNotification, "Your trial expires soon");
  }
}
// @@@SNIPEND
