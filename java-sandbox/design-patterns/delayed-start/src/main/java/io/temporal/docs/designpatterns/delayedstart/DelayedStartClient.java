package io.temporal.docs.designpatterns.delayedstart;

import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import java.time.Duration;

// @@@SNIPSTART java-pattern-delayed-start-client
public class DelayedStartClient {
  public static final String WORKFLOW_ID = "delayed-start";
  public static final String TASK_QUEUE = "delayed-start";

  public static WorkflowExecution startDelayedWorkflow(WorkflowClient client) {
    DelayedStartWorkflow workflow =
        client.newWorkflowStub(
            DelayedStartWorkflow.class,
            WorkflowOptions.newBuilder()
                .setWorkflowId(WORKFLOW_ID)
                .setTaskQueue(TASK_QUEUE)
                .setStartDelay(Duration.ofSeconds(30))
                .build());

    // Calling workflow.start() directly would block until the Workflow completes
    return WorkflowClient.start(workflow::start); // Created now, executes in 30 seconds
  }
}
// @@@SNIPEND
