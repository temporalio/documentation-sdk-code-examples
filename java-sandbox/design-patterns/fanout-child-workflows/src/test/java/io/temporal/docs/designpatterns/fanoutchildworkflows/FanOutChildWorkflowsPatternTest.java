package io.temporal.docs.designpatterns.fanoutchildworkflows;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class FanOutChildWorkflowsPatternTest {
  @Test
  void splitsTheRecordsIntoChunksOneChildPerChunk() {
    List<Integer> processed = new CopyOnWriteArrayList<>();
    try (TestWorkflowEnvironment env = TestWorkflowEnvironment.newInstance()) {
      Worker worker = env.newWorker(Shared.TASK_QUEUE);
      worker.registerWorkflowImplementationTypes(
          FanOutWorkflowImpl.class, RecordBatchWorkflowImpl.class);
      worker.registerActivitiesImplementations((Activities) processed::add);
      env.start();
      WorkflowClient client = env.getWorkflowClient();

      FanOutWorkflow parent =
          client.newWorkflowStub(
              FanOutWorkflow.class,
              WorkflowOptions.newBuilder()
                  .setTaskQueue(Shared.TASK_QUEUE)
                  .setWorkflowId("fanout-java")
                  .build());
      assertEquals(25, parent.run(25, 10));

      // One child per chunk, each with a Workflow ID derived from the parent's and its offset.
      int[][] chunks = {{0, 10}, {10, 10}, {20, 5}};
      for (int[] chunk : chunks) {
        int result =
            client.newUntypedWorkflowStub("fanout-java/batch-" + chunk[0]).getResult(Integer.class);
        assertEquals(chunk[1], result);
      }
    }

    // Every record was processed exactly once.
    List<Integer> sorted = new ArrayList<>(processed);
    Collections.sort(sorted);
    assertEquals(IntStream.range(0, 25).boxed().toList(), sorted);
  }
}
