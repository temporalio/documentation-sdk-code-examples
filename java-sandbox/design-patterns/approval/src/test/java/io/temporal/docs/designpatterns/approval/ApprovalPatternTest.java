package io.temporal.docs.designpatterns.approval;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ApprovalPatternTest {
  private static final String TASK_QUEUE = "approval";
  private static final Duration HOUR = Duration.ofHours(1);

  private TestWorkflowEnvironment testEnv;
  private WorkflowClient client;
  private final AtomicInteger escalationEmails = new AtomicInteger();

  @BeforeEach
  void setUp() {
    testEnv = TestWorkflowEnvironment.newInstance();
    Worker worker = testEnv.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(
        ApprovalWorkflowImpl.class,
        MultiLevelApprovalWorkflowImpl.class,
        EscalatingApprovalWorkflowImpl.class);
    worker.registerActivitiesImplementations(
        (NotificationActivities) escalationEmails::incrementAndGet);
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
            .setWorkflowId("approval-" + UUID.randomUUID())
            .build());
  }

  private static String result(Object workflow) {
    return WorkflowStub.fromTyped(workflow).getResult(String.class);
  }

  private static ApprovalData approval(String approver) {
    return new ApprovalData(approver, "APPROVED", "", 0);
  }

  private static MultiLevelApprovalData level(String level, String decision, String approver) {
    return new MultiLevelApprovalData(level, approver, decision, "");
  }

  @Test
  void approvalBeforeTheTimeout() {
    ApprovalWorkflow workflow = stub(ApprovalWorkflow.class);
    WorkflowClient.start(workflow::execute, "req-1", HOUR);
    testEnv.sleep(Duration.ofMinutes(10));
    workflow.submitApproval(approval("alice"));

    assertEquals("Request req-1 APPROVED by alice", result(workflow));
    assertEquals("APPROVED", workflow.getStatus());
  }

  @Test
  void timeoutWithoutAnApproval() {
    ApprovalWorkflow workflow = stub(ApprovalWorkflow.class);

    assertEquals("Request req-2 timed out", workflow.execute("req-2", HOUR));
    assertEquals("TIMEOUT", workflow.getStatus());
  }

  @Test
  void multiLevelApprovesThroughEveryLevel() {
    MultiLevelApprovalWorkflow workflow = stub(MultiLevelApprovalWorkflow.class);
    WorkflowClient.start(workflow::execute, "req-3", HOUR);
    for (String l : new String[] {"L1", "L2", "L3"}) {
      workflow.submitApproval(level(l, "APPROVED", "alice"));
    }

    assertEquals("Fully approved through all levels", result(workflow));
  }

  @Test
  void multiLevelStopsAtARejection() {
    MultiLevelApprovalWorkflow workflow = stub(MultiLevelApprovalWorkflow.class);
    WorkflowClient.start(workflow::execute, "req-4", HOUR);
    workflow.submitApproval(level("L1", "APPROVED", "alice"));
    workflow.submitApproval(level("L2", "REJECTED", "bob"));

    assertEquals("Rejected at L2 by bob", result(workflow));
  }

  @Test
  void multiLevelTimesOutAtTheMissingLevel() {
    MultiLevelApprovalWorkflow workflow = stub(MultiLevelApprovalWorkflow.class);
    WorkflowClient.start(workflow::execute, "req-5", HOUR);
    workflow.submitApproval(level("L1", "APPROVED", "alice"));
    workflow.submitApproval(level("L2", "APPROVED", "alice"));

    assertEquals("Timeout at L3", result(workflow));
  }

  @Test
  void approvalInTimeIsNotEscalated() {
    EscalatingApprovalWorkflow workflow = stub(EscalatingApprovalWorkflow.class);
    WorkflowClient.start(workflow::execute, "req-6", HOUR);
    workflow.submitApproval(approval("alice"));

    assertEquals("APPROVED by alice", result(workflow));
    assertEquals(0, escalationEmails.get());
  }

  @Test
  void lateApprovalIsEscalated() {
    EscalatingApprovalWorkflow workflow = stub(EscalatingApprovalWorkflow.class);
    WorkflowClient.start(workflow::execute, "req-7", HOUR);
    testEnv.sleep(Duration.ofHours(2));
    workflow.submitApproval(approval("manager"));

    assertEquals("APPROVED by manager (escalated)", result(workflow));
    assertEquals(1, escalationEmails.get());
  }

  @Test
  void escalationTimesOut() {
    assertEquals(
        "Escalation timeout - auto-rejected",
        stub(EscalatingApprovalWorkflow.class).execute("req-8", HOUR));
    assertEquals(1, escalationEmails.get());
  }
}
