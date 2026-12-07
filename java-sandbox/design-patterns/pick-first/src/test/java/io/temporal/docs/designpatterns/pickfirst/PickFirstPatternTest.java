package io.temporal.docs.designpatterns.pickfirst;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.temporal.client.ActivityCompletionException;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowFailedException;
import io.temporal.client.WorkflowOptions;
import io.temporal.failure.ApplicationFailure;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PickFirstPatternTest {
  private static final String TASK_QUEUE = "pick-first-pattern";

  /**
   * The winner branch returns at once. Every other branch runs the real SampleActivityImpl, and
   * each one that a heartbeat stops is recorded as "branch: exception".
   */
  static class RaceActivity implements SampleActivities {
    private final SampleActivities delegate = new SampleActivityImpl();
    private final String winner;
    private final RuntimeException winnerError;
    final List<String> stopped = new CopyOnWriteArrayList<>();

    RaceActivity(String winner, RuntimeException winnerError) {
      this.winner = winner;
      this.winnerError = winnerError;
    }

    @Override
    public String sampleActivity(String branchID) {
      if (branchID.equals(winner)) {
        if (winnerError != null) {
          throw winnerError;
        }
        return "Branch " + branchID + " completed";
      }
      try {
        return delegate.sampleActivity(branchID);
      } catch (ActivityCompletionException e) {
        stopped.add(branchID + ": " + e.getClass().getSimpleName());
        throw e;
      }
    }
  }

  private TestWorkflowEnvironment testEnv;
  private WorkflowClient client;

  @BeforeEach
  void setUp() {
    testEnv = TestWorkflowEnvironment.newInstance();
    client = testEnv.getWorkflowClient();
  }

  @AfterEach
  void tearDown() {
    testEnv.close();
  }

  private void startWorker(RaceActivity activity) {
    Worker worker = testEnv.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(
        PickFirstWorkflowImpl.class, PickFirstWithCleanupImpl.class);
    worker.registerActivitiesImplementations(activity);
    testEnv.start();
  }

  private <T> T stub(Class<T> type) {
    return client.newWorkflowStub(
        type,
        WorkflowOptions.newBuilder()
            .setTaskQueue(TASK_QUEUE)
            .setWorkflowId("pick-first-" + UUID.randomUUID())
            .build());
  }

  private static void waitFor(List<String> list) throws InterruptedException {
    long deadline = System.currentTimeMillis() + 15_000;
    while (list.isEmpty() && System.currentTimeMillis() < deadline) {
      Thread.sleep(100);
    }
  }

  @Test
  void returnsFirstResultAndCancelsTheOther() throws InterruptedException {
    RaceActivity activity = new RaceActivity("option1", null);
    startWorker(activity);

    assertEquals("Branch option1 completed", stub(PickFirstWorkflow.class).pickFirst());
    // The Workflow doesn't wait. By option2's next heartbeat the Workflow has completed, so the
    // heartbeat reports that the Activity no longer exists, which also stops it.
    waitFor(activity.stopped);
    assertEquals(List.of("option2: ActivityNotExistsException"), activity.stopped);
  }

  @Test
  void failsWithTheWinnersError() {
    startWorker(
        new RaceActivity(
            "option2", ApplicationFailure.newNonRetryableFailure("option2 failed", "Failed")));
    PickFirstWorkflow workflow = stub(PickFirstWorkflow.class);

    assertThrows(WorkflowFailedException.class, workflow::pickFirst);
  }

  @Test
  void cleanupWaitsForTheCancelledActivity() {
    RaceActivity activity = new RaceActivity("branch2", null);
    startWorker(activity);

    assertEquals("Branch branch2 completed", stub(PickFirstWithCleanupWorkflow.class).pickFirst());
    // The Workflow waited, so branch1 had already handled its cancellation when it returned.
    assertEquals(List.of("branch1: ActivityCanceledException"), activity.stopped);
  }
}
