package io.temporal.docs.designpatterns.fastslowretries;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.temporal.activity.Activity;
import io.temporal.client.WorkflowOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class FastSlowRetriesPatternTest {
  /** Runs the Workflow against a downstream stand-in that fails a set number of times. */
  private static String run(int failures, List<Integer> attempts) {
    AtomicInteger calls = new AtomicInteger();
    try (TestWorkflowEnvironment env = TestWorkflowEnvironment.newInstance()) {
      Worker worker = env.newWorker("fast-slow-retries");
      worker.registerWorkflowImplementationTypes(FastSlowRetryWorkflowImpl.class);
      worker.registerActivitiesImplementations(
          (DownstreamActivities)
              request -> {
                attempts.add(Activity.getExecutionContext().getInfo().getAttempt());
                if (calls.incrementAndGet() <= failures) {
                  throw new RuntimeException("downstream unavailable");
                }
                return "Handled " + request;
              });
      env.start();
      return env.getWorkflowClient()
          .newWorkflowStub(
              FastSlowRetryWorkflow.class,
              WorkflowOptions.newBuilder()
                  .setTaskQueue("fast-slow-retries")
                  .setWorkflowId("retry-" + UUID.randomUUID())
                  .build())
          .run("req-1");
    }
  }

  @Test
  void transientErrorsRecoverInTheFastPhase() {
    List<Integer> attempts = new CopyOnWriteArrayList<>();
    assertEquals("Handled req-1", run(3, attempts));
    assertEquals(List.of(1, 2, 3, 4), attempts);
  }

  @Test
  void exhaustedFastPhaseSwitchesToSlowRetries() {
    List<Integer> attempts = new CopyOnWriteArrayList<>();
    assertEquals("Handled req-1", run(12, attempts));
    // Ten fast attempts, then a new Activity whose third attempt succeeds.
    assertEquals(List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 1, 2, 3), attempts);
  }
}
