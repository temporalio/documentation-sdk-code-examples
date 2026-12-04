package io.temporal.docs.designpatterns.childworkflows;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.api.enums.v1.EventType;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.api.history.v1.HistoryEvent;
import io.temporal.api.workflowservice.v1.DescribeWorkflowExecutionRequest;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.docs.designpatterns.childworkflows.ChildWorkflows.ApprovalWorkflowImpl;
import io.temporal.docs.designpatterns.childworkflows.ChildWorkflows.ChildWorkflowImpl;
import io.temporal.docs.designpatterns.childworkflows.ChildWorkflows.FulfillmentWorkflowImpl;
import io.temporal.docs.designpatterns.childworkflows.ChildWorkflows.LongRunningChildWorkflowImpl;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ChildWorkflowsPatternTest {
  private static final String TASK_QUEUE = "child-workflows-pattern";

  private TestWorkflowEnvironment testEnv;
  private WorkflowClient client;

  @BeforeEach
  void setUp() {
    testEnv = TestWorkflowEnvironment.newInstance();
    Worker worker = testEnv.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(
        ChildWorkflowImpl.class,
        LongRunningChildWorkflowImpl.class,
        ApprovalWorkflowImpl.class,
        FulfillmentWorkflowImpl.class,
        ParentWorkflowImpl.class,
        AsyncParentWorkflowImpl.class,
        ParallelParentWorkflowImpl.class,
        FireAndForgetParentWorkflowImpl.class,
        ConditionalParentWorkflowImpl.class);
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
            .setWorkflowId("child-pattern-" + UUID.randomUUID())
            .build());
  }

  /** Workflow IDs of the Child Workflows a parent started, read from its Event History. */
  private List<String> childWorkflowIds(Object parent) {
    String workflowId = WorkflowStub.fromTyped(parent).getExecution().getWorkflowId();
    return client.fetchHistory(workflowId).getEvents().stream()
        .filter(e -> e.getEventType() == EventType.EVENT_TYPE_CHILD_WORKFLOW_EXECUTION_STARTED)
        .map(HistoryEvent::getChildWorkflowExecutionStartedEventAttributes)
        .map(a -> a.getWorkflowExecution().getWorkflowId())
        .toList();
  }

  private WorkflowExecutionStatus status(String workflowId) {
    return testEnv
        .getWorkflowServiceStubs()
        .blockingStub()
        .describeWorkflowExecution(
            DescribeWorkflowExecutionRequest.newBuilder()
                .setNamespace(testEnv.getNamespace())
                .setExecution(WorkflowExecution.newBuilder().setWorkflowId(workflowId))
                .build())
        .getWorkflowExecutionInfo()
        .getStatus();
  }

  @Test
  void syncParentWaitsForChildResult() {
    assertEquals("Parent received: processed order-1", stub(ParentWorkflow.class).execute("order-1"));
  }

  @Test
  void asyncParentReturnsChildWorkflowId() {
    String childId = stub(AsyncParentWorkflow.class).execute("order-1");

    assertTrue(childId.startsWith("child-"));
    assertEquals(
        "processed order-1", client.newUntypedWorkflowStub(childId).getResult(String.class));
  }

  @Test
  void parallelParentJoinsResultsInOrder() {
    ParallelParentWorkflow parent = stub(ParallelParentWorkflow.class);

    assertEquals("processed a, processed b, processed c", parent.execute(List.of("a", "b", "c")));
    assertEquals(3, childWorkflowIds(parent).size());
  }

  @Test
  void fireAndForgetChildOutlivesParent() {
    FireAndForgetParentWorkflow parent = stub(FireAndForgetParentWorkflow.class);
    parent.execute("report");

    List<String> children = childWorkflowIds(parent);
    assertEquals(1, children.size());
    assertEquals(
        WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING, status(children.get(0)));
    assertEquals(
        "finished report", client.newUntypedWorkflowStub(children.get(0)).getResult(String.class));
  }

  @Test
  void conditionalParentSkipsApprovalWhenNotRequired() {
    ConditionalParentWorkflow parent = stub(ConditionalParentWorkflow.class);

    assertEquals("Order o-1 fulfilled", parent.execute(new Order("o-1", false, 5000)));
    assertEquals(1, childWorkflowIds(parent).size());
  }

  @Test
  void conditionalParentFulfillsApprovedOrder() {
    ConditionalParentWorkflow parent = stub(ConditionalParentWorkflow.class);

    assertEquals("Order o-2 fulfilled", parent.execute(new Order("o-2", true, 500)));
    assertEquals(2, childWorkflowIds(parent).size());
  }

  @Test
  void conditionalParentRejectsOrderThatApprovalTurnsDown() {
    ConditionalParentWorkflow parent = stub(ConditionalParentWorkflow.class);

    assertEquals("Order rejected", parent.execute(new Order("o-3", true, 5000)));
    assertEquals(1, childWorkflowIds(parent).size());
  }
}
