package io.temporal.docs.designpatterns.mapreducetree;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowFailedException;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.failure.ApplicationFailure;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MapReduceTreePatternTest {
  private TestWorkflowEnvironment env;
  private WorkflowClient client;

  @BeforeEach
  void setUp() {
    env = TestWorkflowEnvironment.newInstance();
    Worker worker = env.newWorker(Shared.TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(NodeWorkflowImpl.class, LeafWorkflowImpl.class);
    worker.registerActivitiesImplementations(new ActivitiesImpl());
    env.start();
    client = env.getWorkflowClient();
  }

  @AfterEach
  void tearDown() {
    env.close();
  }

  @Test
  void splitsRecordsIntoATreeAndAggregatesEveryLeafResult() {
    List<String> records = IntStream.range(0, 20).mapToObj(i -> "r" + i).toList();
    String rootId = "mapreduce-java-" + UUID.randomUUID();
    NodeWorkflow root =
        client.newWorkflowStub(
            NodeWorkflow.class,
            WorkflowOptions.newBuilder()
                .setTaskQueue(Shared.TASK_QUEUE)
                .setWorkflowId(rootId)
                .build());
    List<String> results = new ArrayList<>(root.run(records, 0, ""));

    // Every record's result reached the Root, once.
    List<String> expected = new ArrayList<>(records.stream().map(r -> "processed-" + r).toList());
    results.sort(null);
    expected.sort(null);
    assertEquals(expected, results);

    // 20 records split into two Nodes of 10, each split again into two of 5. Those
    // are at the threshold, so each starts one Leaf per record. Every child completed.
    List<String> tree = new ArrayList<>();
    for (int i = 0; i < 2; i++) {
      tree.add(rootId + "/node-d1-" + i);
      for (int j = 0; j < 2; j++) {
        String node = rootId + "/node-d1-" + i + "/node-d2-" + j;
        tree.add(node);
        for (int n = i * 10 + j * 5; n < i * 10 + j * 5 + 5; n++) {
          tree.add(node + "/leaf-r" + n);
        }
      }
    }
    assertEquals(26, tree.size());
    for (String workflowId : tree) {
      WorkflowStub stub = client.newUntypedWorkflowStub(workflowId);
      // A child finishes after its Signal reaches the parent, so it can still be running here.
      stub.getResult(Object.class);
      assertEquals(
          WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED,
          stub.describe().getWorkflowExecutionInfo().getStatus(),
          workflowId);
    }
  }

  @Test
  void failsTheWorkflowWhenTheTreeIsTooDeep() {
    NodeWorkflow node =
        client.newWorkflowStub(
            NodeWorkflow.class,
            WorkflowOptions.newBuilder()
                .setTaskQueue(Shared.TASK_QUEUE)
                .setWorkflowId("mapreduce-java-" + UUID.randomUUID())
                .setWorkflowExecutionTimeout(Duration.ofSeconds(10))
                .build());
    WorkflowFailedException err =
        assertThrows(
            WorkflowFailedException.class, () -> node.run(List.of("r0"), Shared.MAX_DEPTH + 1, ""));
    ApplicationFailure cause = assertInstanceOf(ApplicationFailure.class, err.getCause());
    assertEquals("Tree depth exceeded " + Shared.MAX_DEPTH, cause.getOriginalMessage());
  }
}
