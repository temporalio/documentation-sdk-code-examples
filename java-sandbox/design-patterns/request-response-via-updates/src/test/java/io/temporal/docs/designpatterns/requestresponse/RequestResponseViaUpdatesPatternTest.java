package io.temporal.docs.designpatterns.requestresponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RequestResponseViaUpdatesPatternTest {
  private static final String TASK_QUEUE = "request-response-via-updates";

  private TestWorkflowEnvironment testEnv;
  private WorkflowClient client;

  @BeforeEach
  void setUp() {
    testEnv = TestWorkflowEnvironment.newInstance();
    Worker worker = testEnv.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(TaskWorkflowImpl.class);
    testEnv.start();
    client = testEnv.getWorkflowClient();
  }

  @AfterEach
  void tearDown() {
    testEnv.close();
  }

  private TaskWorkflow start(String workflowId) {
    TaskWorkflow workflow =
        client.newWorkflowStub(
            TaskWorkflow.class,
            WorkflowOptions.newBuilder()
                .setTaskQueue(TASK_QUEUE)
                .setWorkflowId(workflowId)
                .build());
    WorkflowClient.start(workflow::run);
    return workflow;
  }

  @Test
  void assignTaskReturnsATypedResult() {
    TaskWorkflow workflow = start("tasks-java-1");

    AssignmentResult first = workflow.assignTask("review");
    AssignmentResult second = workflow.assignTask("deploy");

    assertEquals("review", first.taskName());
    assertEquals(1, first.totalTasks());
    assertEquals(2, second.totalTasks());
    assertNotNull(first.assignmentId());
    assertNotEquals(first.assignmentId(), second.assignmentId());
    assertEquals(List.of("review", "deploy"), workflow.getTasks());
  }

  @Test
  void validatorRejectsTasksPastTheLimit() {
    TaskWorkflow workflow = start("tasks-java-2");
    for (int i = 0; i < TaskWorkflowImpl.MAX_TASKS; i++) {
      workflow.assignTask("task-" + i);
    }

    WorkflowUpdateException err =
        assertThrows(WorkflowUpdateException.class, () -> workflow.assignTask("one-too-many"));

    assertTrue(
        err.getCause().getMessage().contains("Task limit reached"), err.getCause().getMessage());
    assertEquals(TaskWorkflowImpl.MAX_TASKS, workflow.getTasks().size());
  }
}
