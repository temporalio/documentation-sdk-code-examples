package io.temporal.docs.designpatterns.localactivities;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.temporal.api.enums.v1.EventType;
import io.temporal.api.history.v1.HistoryEvent;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.common.WorkflowExecutionHistory;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LocalActivitiesPatternTest {
  @Test
  void runsAllThreeActivitiesInOneWorkflowTask() {
    try (TestWorkflowEnvironment env = TestWorkflowEnvironment.newInstance()) {
      Worker worker = env.newWorker(Shared.TASK_QUEUE);
      worker.registerWorkflowImplementationTypes(TransactionWorkflowImpl.class);
      worker.registerActivitiesImplementations(new ActivitiesImpl());
      env.start();
      WorkflowClient client = env.getWorkflowClient();

      String workflowId = "local-activities-java-" + UUID.randomUUID();
      TransactionWorkflow workflow =
          client.newWorkflowStub(
              TransactionWorkflow.class,
              WorkflowOptions.newBuilder()
                  .setTaskQueue(Shared.TASK_QUEUE)
                  .setWorkflowId(workflowId)
                  .build());
      Transaction tx = workflow.processTransaction(new TransactionRequest("tx-1", 100));
      assertEquals("tx-1", tx.id);
      assertEquals(100, tx.amount);
      assertEquals("settled", tx.status);

      WorkflowExecutionHistory history = client.fetchHistory(workflowId);
      // Each Local Activity is recorded as a marker, not as Activity Task events.
      assertEquals(3, count(history, EventType.EVENT_TYPE_MARKER_RECORDED));
      assertEquals(0, count(history, EventType.EVENT_TYPE_ACTIVITY_TASK_SCHEDULED));
      // All three ran inside a single Workflow Task.
      assertEquals(1, count(history, EventType.EVENT_TYPE_WORKFLOW_TASK_COMPLETED));
    }
  }

  private static long count(WorkflowExecutionHistory history, EventType type) {
    return history.getEvents().stream().map(HistoryEvent::getEventType).filter(type::equals).count();
  }
}
