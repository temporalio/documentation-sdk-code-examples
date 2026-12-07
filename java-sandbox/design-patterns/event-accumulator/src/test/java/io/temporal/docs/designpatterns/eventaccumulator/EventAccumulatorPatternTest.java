package io.temporal.docs.designpatterns.eventaccumulator;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.client.BatchRequest;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EventAccumulatorPatternTest {
  private static final String TASK_QUEUE = "event-accumulator";

  /** Records each batch processItems receives. */
  static class RecordingActivities implements Activities {
    final List<List<Shared.OrderItem>> batches = new CopyOnWriteArrayList<>();

    @Override
    public String processItems(String bucketKey, List<Shared.OrderItem> items) {
      batches.add(items);
      return new Activities.Impl().processItems(bucketKey, items);
    }
  }

  private TestWorkflowEnvironment testEnv;
  private WorkflowClient client;
  private RecordingActivities activities;

  @BeforeEach
  void setUp() {
    testEnv = TestWorkflowEnvironment.newInstance();
    Worker worker = testEnv.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(AccumulatorWorkflow.Impl.class);
    activities = new RecordingActivities();
    worker.registerActivitiesImplementations(activities);
    testEnv.start();
    client = testEnv.getWorkflowClient();
  }

  @AfterEach
  void tearDown() {
    testEnv.close();
  }

  private static Shared.OrderItem item(String orderId, String itemId) {
    return new Shared.OrderItem(orderId, itemId);
  }

  private AccumulatorWorkflow stub(String workflowId) {
    return client.newWorkflowStub(
        AccumulatorWorkflow.class,
        WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).setWorkflowId(workflowId).build());
  }

  /** A producer: Signal-With-Start on the bucket's Workflow ID. */
  private void send(String workflowId, String bucketKey, Shared.OrderItem item) {
    AccumulatorWorkflow workflow = stub(workflowId);
    BatchRequest request = client.newSignalWithStartRequest();
    request.add(workflow::accumulate, bucketKey, List.of(), List.of());
    request.add(workflow::addItem, item);
    client.signalWithStart(request);
  }

  private String result(String workflowId) {
    return client.newUntypedWorkflowStub(workflowId).getResult(String.class);
  }

  @Test
  void eachSignalResetsTheWindowAndDuplicatesAreDropped() {
    send("accumulator-order-A", "order-A", item("order-A", "item-1"));
    testEnv.sleep(Duration.ofSeconds(8));
    send("accumulator-order-A", "order-A", item("order-A", "item-2"));
    testEnv.sleep(Duration.ofSeconds(8));
    send("accumulator-order-A", "order-A", item("order-A", "item-1"));
    send("accumulator-order-A", "order-A", item("order-B", "item-3"));
    testEnv.sleep(Duration.ofSeconds(8));
    // 24 seconds have passed, but never 10 without a Signal.
    assertEquals(
        WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING,
        client.newUntypedWorkflowStub("accumulator-order-A").describe().getStatus());

    assertEquals("Order order-A: 2 items fulfilled", result("accumulator-order-A"));
    assertEquals(
        List.of(List.of(item("order-A", "item-1"), item("order-A", "item-2"))), activities.batches);
  }

  @Test
  void flushProcessesTheBatchWithoutWaiting() {
    send("accumulator-order-flush", "order-flush", item("order-flush", "item-1"));
    client.newWorkflowStub(AccumulatorWorkflow.class, "accumulator-order-flush").flush();

    assertEquals("Order order-flush: 1 items fulfilled", result("accumulator-order-flush"));
  }

  @Test
  void stateCarriedFromThePreviousRunStillDeduplicates() {
    AccumulatorWorkflow workflow = stub("accumulator-order-carried");
    WorkflowClient.start(
        workflow::accumulate,
        "order-carried",
        List.of(item("order-carried", "item-1")),
        List.of("item-1"));
    workflow.addItem(item("order-carried", "item-1"));
    workflow.addItem(item("order-carried", "item-2"));

    assertEquals("Order order-carried: 2 items fulfilled", result("accumulator-order-carried"));
    assertEquals(
        List.of(List.of(item("order-carried", "item-1"), item("order-carried", "item-2"))),
        activities.batches);
  }
}
