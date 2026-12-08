package io.temporal.docs.designpatterns.earlyreturnlocal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.temporal.api.enums.v1.EventType;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.api.enums.v1.WorkflowIdConflictPolicy;
import io.temporal.api.history.v1.HistoryEvent;
import io.temporal.client.UpdateOptions;
import io.temporal.client.WithStartWorkflowOperation;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EarlyReturnLocalActivitiesPatternTest {
  private final List<String> calls = new CopyOnWriteArrayList<>();
  private TestWorkflowEnvironment env;
  private WorkflowClient client;

  /** Records the Phase 2 Activities the Workflow runs. */
  private class RecordingActivities extends ActivitiesImpl {
    @Override
    public void completeTransaction(Transaction tx) {
      calls.add("complete");
      super.completeTransaction(tx);
    }

    @Override
    public void cancelTransaction(Transaction tx) {
      calls.add("cancel " + tx.status);
    }
  }

  @BeforeEach
  void setUp() {
    env = TestWorkflowEnvironment.newInstance();
    Worker worker = env.newWorker(Shared.TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(TransactionWorkflowImpl.class);
    worker.registerActivitiesImplementations(new RecordingActivities());
    env.start();
    client = env.getWorkflowClient();
  }

  @AfterEach
  void tearDown() {
    env.close();
  }

  private Transaction startTransaction(TransactionRequest req, String workflowId) {
    TransactionWorkflow workflow =
        client.newWorkflowStub(
            TransactionWorkflow.class,
            WorkflowOptions.newBuilder()
                .setWorkflowId(workflowId)
                .setTaskQueue(Shared.TASK_QUEUE)
                .setWorkflowIdConflictPolicy(
                    WorkflowIdConflictPolicy.WORKFLOW_ID_CONFLICT_POLICY_FAIL)
                .build());
    return WorkflowClient.executeUpdateWithStart(
        workflow::getResult,
        req,
        UpdateOptions.<Transaction>newBuilder().build(),
        new WithStartWorkflowOperation<>(workflow::processTransaction, req));
  }

  @Test
  void returnsAfterPhase1WhilePhase2Runs() {
    String workflowId = "tx-java-" + UUID.randomUUID();
    Transaction tx = startTransaction(new TransactionRequest(10, "USD"), workflowId);
    assertTrue(tx.id.startsWith("tx-"));
    assertEquals("INITIALIZED", tx.status);

    // Settlement is still running when the caller gets the transaction.
    assertEquals(
        WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING,
        client.newUntypedWorkflowStub(workflowId).describe().getWorkflowExecutionInfo().getStatus());
    client.newUntypedWorkflowStub(workflowId).getResult(Void.class);
    assertEquals(List.of("complete"), calls);

    List<EventType> events = new ArrayList<>();
    for (HistoryEvent event : client.fetchHistory(workflowId).getEvents()) {
      events.add(event.getEventType());
    }
    int updateCompleted = events.indexOf(EventType.EVENT_TYPE_WORKFLOW_EXECUTION_UPDATE_COMPLETED);
    // Both Phase 1 Local Activities ran, as markers, in the first Workflow Task. That
    // task also scheduled Phase 2 and completed the Update, before Phase 2 finished.
    assertEquals(2, count(events, EventType.EVENT_TYPE_MARKER_RECORDED));
    assertEquals(
        1, count(events.subList(0, updateCompleted), EventType.EVENT_TYPE_WORKFLOW_TASK_COMPLETED));
    assertTrue(updateCompleted < events.indexOf(EventType.EVENT_TYPE_ACTIVITY_TASK_COMPLETED));
  }

  @Test
  void failedValidationFailsTheUpdateWithoutCompensation() {
    String workflowId = "tx-java-" + UUID.randomUUID();
    WorkflowUpdateException err =
        assertThrows(
            WorkflowUpdateException.class,
            () -> startTransaction(new TransactionRequest(0, "USD"), workflowId));
    assertTrue(rootMessage(err).contains("invalid amount"), rootMessage(err));
    client.newUntypedWorkflowStub(workflowId).getResult(Void.class);
    // There was no transaction to cancel.
    assertEquals(List.of(), calls);
  }

  @Test
  void failedInitializationFailsTheUpdateAndCancels() {
    String workflowId = "tx-java-" + UUID.randomUUID();
    WorkflowUpdateException err =
        assertThrows(
            WorkflowUpdateException.class,
            () -> startTransaction(new TransactionRequest(10, "XYZ"), workflowId));
    assertTrue(rootMessage(err).contains("no ledger for currency XYZ"), rootMessage(err));
    client.newUntypedWorkflowStub(workflowId).getResult(Void.class);
    // The validated transaction is cancelled instead of settled.
    assertEquals(List.of("cancel VALIDATED"), calls);
  }

  private static long count(List<EventType> events, EventType type) {
    return events.stream().filter(type::equals).count();
  }

  private static String rootMessage(Throwable err) {
    StringBuilder messages = new StringBuilder();
    for (Throwable t = err; t != null; t = t.getCause()) {
      messages.append(t.getMessage()).append(" | ");
    }
    return messages.toString();
  }
}
