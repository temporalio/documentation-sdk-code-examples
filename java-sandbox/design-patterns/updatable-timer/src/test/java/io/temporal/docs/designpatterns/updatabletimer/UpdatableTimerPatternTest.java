package io.temporal.docs.designpatterns.updatabletimer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UpdatableTimerPatternTest {
  private static final String TASK_QUEUE = "updatable-timer";
  private static final long HOUR = Duration.ofHours(1).toMillis();

  private TestWorkflowEnvironment testEnv;
  private WorkflowClient client;

  @BeforeEach
  void setUp() {
    testEnv = TestWorkflowEnvironment.newInstance();
    Worker worker = testEnv.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(
        ApprovalWorkflowImpl.class, MultiExtensionApprovalWorkflowImpl.class);
    testEnv.start();
    client = testEnv.getWorkflowClient();
  }

  @AfterEach
  void tearDown() {
    testEnv.close();
  }

  private <T> T stub(Class<T> type) {
    return client.newWorkflowStub(
        type,
        WorkflowOptions.newBuilder()
            .setTaskQueue(TASK_QUEUE)
            .setWorkflowId("timer-" + UUID.randomUUID())
            .build());
  }

  private static String result(Object workflow) {
    return WorkflowStub.fromTyped(workflow).getResult(String.class);
  }

  @Test
  void approvalBeforeTheDeadline() {
    ApprovalWorkflow workflow = stub(ApprovalWorkflow.class);
    WorkflowClient.start(workflow::execute, testEnv.currentTimeMillis() + HOUR);
    testEnv.sleep(Duration.ofMinutes(10));
    workflow.approve();

    assertEquals("APPROVED", result(workflow));
  }

  @Test
  void noApprovalByTheDeadline() {
    long start = testEnv.currentTimeMillis();

    assertEquals("REJECTED", stub(ApprovalWorkflow.class).execute(start + HOUR));
    assertTrue(testEnv.currentTimeMillis() - start >= HOUR);
  }

  @Test
  void eachExtensionMovesTheDeadline() {
    long start = testEnv.currentTimeMillis();
    MultiExtensionApprovalWorkflow workflow = stub(MultiExtensionApprovalWorkflow.class);
    WorkflowClient.start(workflow::execute, start + HOUR);
    testEnv.sleep(Duration.ofMinutes(30));
    workflow.extendDeadline(start + 2 * HOUR);
    testEnv.sleep(Duration.ofMinutes(60));
    workflow.extendDeadline(start + 3 * HOUR);
    testEnv.sleep(Duration.ofMinutes(60));
    // 2.5 hours in: past both earlier deadlines, but the Workflow is still waiting.
    assertEquals(
        WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING,
        WorkflowStub.fromTyped(workflow).describe().getStatus());

    assertEquals("REJECTED", result(workflow));
    assertTrue(testEnv.currentTimeMillis() - start >= 3 * HOUR);
  }

  @Test
  void approvalIsCheckedWhenTheTimerExpires() {
    long start = testEnv.currentTimeMillis();
    MultiExtensionApprovalWorkflow workflow = stub(MultiExtensionApprovalWorkflow.class);
    WorkflowClient.start(workflow::execute, start + HOUR);
    testEnv.sleep(Duration.ofMinutes(10));
    workflow.approve();

    assertEquals("APPROVED", result(workflow));
    // The Workflow still waits for the deadline after the approval.
    assertTrue(testEnv.currentTimeMillis() - start >= HOUR);
  }
}
