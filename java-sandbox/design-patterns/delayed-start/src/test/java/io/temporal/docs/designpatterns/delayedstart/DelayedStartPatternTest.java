package io.temporal.docs.designpatterns.delayedstart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.api.enums.v1.EventType;
import io.temporal.api.history.v1.HistoryEvent;
import io.temporal.client.BatchRequest;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DelayedStartPatternTest {
  private static final String TASK_QUEUE = DelayedStartClient.TASK_QUEUE;

  private TestWorkflowEnvironment testEnv;
  private WorkflowClient client;

  @BeforeEach
  void setUp() {
    testEnv = TestWorkflowEnvironment.newInstance();
    Worker worker = testEnv.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(
        DelayedStartWorkflow.Impl.class,
        NotificationWorkflowImpl.class,
        DelayedOrderWorkflowImpl.class);
    testEnv.start();
    client = testEnv.getWorkflowClient();
  }

  @AfterEach
  void tearDown() {
    testEnv.close();
  }

  private List<HistoryEvent> history(WorkflowExecution execution) {
    return client.fetchHistory(execution.getWorkflowId(), execution.getRunId()).getEvents();
  }

  private Duration backoff(WorkflowExecution execution) {
    com.google.protobuf.Duration backoff =
        history(execution)
            .get(0)
            .getWorkflowExecutionStartedEventAttributes()
            .getFirstWorkflowTaskBackoff();
    return Duration.ofSeconds(backoff.getSeconds(), backoff.getNanos());
  }

  private boolean taskStarted(WorkflowExecution execution) {
    return history(execution).stream()
        .anyMatch(e -> e.getEventType() == EventType.EVENT_TYPE_WORKFLOW_TASK_STARTED);
  }

  @Test
  void startReturnsRightAwayAndRunsAfterTheDelay() {
    WorkflowExecution execution = DelayedStartClient.startDelayedWorkflow(client);

    assertEquals(Duration.ofSeconds(30), backoff(execution));
    assertFalse(taskStarted(execution), "no Workflow code runs during the delay");
    // The time-skipping test server skips the delay when the result is awaited.
    assertEquals(
        "started",
        client.newUntypedWorkflowStub(execution.getWorkflowId()).getResult(String.class));
  }

  @Test
  void notificationIsDelayedOneHour() {
    WorkflowExecution execution = NotificationClient.scheduleNotification(client);

    assertEquals(Duration.ofHours(1), backoff(execution));
    assertFalse(taskStarted(execution));
  }

  @Test
  void signalWithStartEndsTheDelayAndCancelsTheOrder() {
    WorkflowOptions options =
        WorkflowOptions.newBuilder()
            .setWorkflowId("order-java-1")
            .setTaskQueue(TASK_QUEUE)
            .setStartDelay(Duration.ofHours(1))
            .build();
    DelayedOrderWorkflow order = client.newWorkflowStub(DelayedOrderWorkflow.class, options);
    WorkflowExecution execution = WorkflowClient.start(order::processOrder, "order-1");

    // On a real server a regular Signal is buffered and the Workflow keeps waiting.
    // The in-memory test server starts the Workflow Task early instead, so this
    // test doesn't check for that.
    order.cancel();

    // Signal-With-Start ends the delay, and the Workflow sees the cancel Signals.
    DelayedOrderWorkflow signalWithStart = client.newWorkflowStub(DelayedOrderWorkflow.class, options);
    BatchRequest request = client.newSignalWithStartRequest();
    request.add(signalWithStart::processOrder, "order-1");
    request.add(signalWithStart::cancel);
    client.signalWithStart(request);

    WorkflowStub.fromTyped(order).getResult(Void.class);
    assertTrue(taskStarted(execution));
    assertEquals("CANCELLED", order.getStatus());
  }

  @Test
  void orderWithoutCancelIsProcessed() {
    DelayedOrderWorkflow order =
        client.newWorkflowStub(
            DelayedOrderWorkflow.class,
            WorkflowOptions.newBuilder().setWorkflowId("order-java-2").setTaskQueue(TASK_QUEUE).build());
    order.processOrder("order-2");

    assertEquals("COMPLETED", order.getStatus());
  }
}
