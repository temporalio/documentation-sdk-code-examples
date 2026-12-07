package io.temporal.docs.designpatterns.resumableactivity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.temporal.api.enums.v1.IndexedValueType;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.common.SearchAttributeKey;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ResumableActivityPatternTest {
  private static final String TASK_QUEUE = "resumable-activity";

  private TestWorkflowEnvironment testEnv;
  private WorkflowClient client;
  private final List<String> attemptedAccounts = new CopyOnWriteArrayList<>();

  @BeforeEach
  void setUp() {
    testEnv = TestWorkflowEnvironment.newInstance();
    // The Workflow sets the TransferStatus Search Attribute, so the server must know it.
    testEnv.registerSearchAttribute("TransferStatus", IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD);
    Worker worker = testEnv.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(TransferWorkflowImpl.class);
    TransferActivities activities = new TransferActivities.Impl();
    worker.registerActivitiesImplementations(
        (TransferActivities)
            transfer -> {
              attemptedAccounts.add(transfer.getToAccount());
              return activities.executeTransfer(transfer);
            });
    testEnv.start();
    client = testEnv.getWorkflowClient();
  }

  @AfterEach
  void tearDown() {
    testEnv.close();
  }

  private TransferWorkflow start() {
    TransferWorkflow workflow =
        client.newWorkflowStub(
            TransferWorkflow.class,
            WorkflowOptions.newBuilder()
                .setTaskQueue(TASK_QUEUE)
                .setWorkflowId("transfer-" + UUID.randomUUID())
                .build());
    WorkflowClient.start(workflow::run, new TransferInput("account-1", "invalid-account", 500));
    return workflow;
  }

  private static void waitForStatus(TransferWorkflow workflow, String status) throws Exception {
    for (int i = 0; i < 100 && !workflow.getStatus().equals(status); i++) {
      Thread.sleep(100);
    }
    assertEquals(status, workflow.getStatus());
  }

  @Test
  void parksForACorrectionThenCompletesAfterApproval() throws Exception {
    TransferWorkflow workflow = start();

    waitForStatus(workflow, "AWAITING_CORRECTION");
    // The error is non-retryable, so the Workflow parked after a single attempt.
    assertEquals(List.of("invalid-account"), attemptedAccounts);
    assertEquals(
        "AWAITING_CORRECTION",
        WorkflowStub.fromTyped(workflow)
            .describe()
            .getTypedSearchAttributes()
            .get(SearchAttributeKey.forKeyword("TransferStatus")));

    workflow.retryWithCorrection("account-123");
    waitForStatus(workflow, "AWAITING_APPROVAL");
    assertEquals(List.of("invalid-account", "account-123"), attemptedAccounts);

    workflow.approve(true);
    assertEquals(
        "Transfer of 500.00 to account-123 completed",
        WorkflowStub.fromTyped(workflow).getResult(String.class));
  }

  @Test
  void clientCanRejectTheCorrectedTransfer() throws Exception {
    TransferWorkflow workflow = start();
    waitForStatus(workflow, "AWAITING_CORRECTION");
    workflow.retryWithCorrection("account-123");
    waitForStatus(workflow, "AWAITING_APPROVAL");

    workflow.approve(false);
    assertEquals(
        "Transfer rejected by client", WorkflowStub.fromTyped(workflow).getResult(String.class));
  }
}
