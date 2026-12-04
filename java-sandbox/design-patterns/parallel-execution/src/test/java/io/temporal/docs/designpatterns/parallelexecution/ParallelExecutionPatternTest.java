package io.temporal.docs.designpatterns.parallelexecution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowFailedException;
import io.temporal.client.WorkflowOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ParallelExecutionPatternTest {
  private static final String TASK_QUEUE = "parallel-execution-pattern";

  /** Wraps the process Activity and records the most Activities running at once. */
  static class ConcurrencyTrackingActivity implements ProcessingActivity {
    private final ProcessingActivity delegate = new ProcessingActivityImpl();
    private final AtomicInteger inFlight = new AtomicInteger();
    final AtomicInteger max = new AtomicInteger();

    @Override
    public String process(String item) {
      max.accumulateAndGet(inFlight.incrementAndGet(), Math::max);
      try {
        Thread.sleep(200);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      } finally {
        inFlight.decrementAndGet();
      }
      return delegate.process(item);
    }
  }

  private TestWorkflowEnvironment testEnv;
  private WorkflowClient client;
  private ConcurrencyTrackingActivity activity;

  @BeforeEach
  void setUp() {
    testEnv = TestWorkflowEnvironment.newInstance();
    Worker worker = testEnv.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(
        ParallelWorkflowImpl.class, BatchWorkflowImpl.class, ResilientParallelWorkflowImpl.class);
    activity = new ConcurrencyTrackingActivity();
    worker.registerActivitiesImplementations(activity);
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
            .setWorkflowId("parallel-pattern-" + UUID.randomUUID())
            .build());
  }

  @Test
  void parallelRunsEveryActivityAtOnce() {
    List<String> results = stub(ParallelWorkflow.class).processInParallel(List.of("a", "b", "c", "d"));

    assertEquals(List.of("processed a", "processed b", "processed c", "processed d"), results);
    assertEquals(4, activity.max.get());
  }

  @Test
  void parallelFailsWhenAnyActivityFails() {
    ParallelWorkflow workflow = stub(ParallelWorkflow.class);

    assertThrows(
        WorkflowFailedException.class, () -> workflow.processInParallel(List.of("a", "invalid-b")));
  }

  @Test
  void batchNeverExceedsMaxParallel() {
    BatchResult result =
        stub(BatchWorkflow.class).processBatch(List.of("a", "b", "c", "d", "e"), 2);

    assertEquals(
        List.of("processed a", "processed b", "processed c", "processed d", "processed e"),
        result.results());
    assertEquals(2, activity.max.get());
  }

  @Test
  void errorHandlingReturnsPartialResults() {
    List<Result> results =
        stub(ResilientParallelWorkflow.class)
            .processWithErrorHandling(List.of("a", "invalid-b", "c"))
            .results();

    assertEquals(Result.succeeded("a", "processed a"), results.get(0));
    assertEquals("invalid-b", results.get(1).item());
    assertNull(results.get(1).output());
    assertTrue(results.get(1).error().contains("activityType='Process'"), results.get(1).error());
    assertEquals(Result.succeeded("c", "processed c"), results.get(2));
  }
}
