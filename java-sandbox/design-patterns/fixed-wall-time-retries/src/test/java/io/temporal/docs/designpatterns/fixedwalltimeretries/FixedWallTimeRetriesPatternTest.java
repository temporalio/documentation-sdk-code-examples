package io.temporal.docs.designpatterns.fixedwalltimeretries;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.temporal.api.enums.v1.RetryState;
import io.temporal.client.WorkflowFailedException;
import io.temporal.client.WorkflowOptions;
import io.temporal.failure.ActivityFailure;
import io.temporal.failure.ApplicationFailure;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class FixedWallTimeRetriesPatternTest {
  private static final String TASK_QUEUE = "fixed-wall-time-retries";
  private TestWorkflowEnvironment testEnv;

  /** A stand-in payment processor that fails a set number of times and counts attempts. */
  static class Processor implements PaymentActivities {
    private final int failures;
    final AtomicInteger attempts = new AtomicInteger();

    Processor(int failures) {
      this.failures = failures;
    }

    @Override
    public String authorizeTransaction(String transactionId) {
      if (attempts.incrementAndGet() <= failures) {
        throw new RuntimeException("processor unavailable");
      }
      return "Authorized " + transactionId;
    }
  }

  @AfterEach
  void tearDown() {
    testEnv.close();
  }

  private <T> T stub(Class<T> type, Processor processor) {
    testEnv = TestWorkflowEnvironment.newInstance();
    Worker worker = testEnv.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(
        PaymentAuthWorkflowImpl.class, ShortSlaPaymentAuthWorkflowImpl.class);
    worker.registerActivitiesImplementations(processor);
    testEnv.start();
    return testEnv
        .getWorkflowClient()
        .newWorkflowStub(
            type,
            WorkflowOptions.newBuilder()
                .setTaskQueue(TASK_QUEUE)
                .setWorkflowId("auth-" + UUID.randomUUID())
                .build());
  }

  /**
   * The server stops when the next retry can't start before the deadline, so the cause is the
   * last attempt's error and the retry state records the timeout.
   */
  private static void assertSlaBreached(WorkflowFailedException err) {
    assertTrue(err.getCause() instanceof ActivityFailure, String.valueOf(err.getCause()));
    ActivityFailure failure = (ActivityFailure) err.getCause();
    assertEquals(RetryState.RETRY_STATE_TIMEOUT, failure.getRetryState());
    assertTrue(failure.getCause() instanceof ApplicationFailure, String.valueOf(failure.getCause()));
  }

  @Test
  void retriesUntilSuccessWithinTheBudget() {
    Processor processor = new Processor(2);
    assertEquals("Authorized tx-1", stub(PaymentAuthWorkflow.class, processor).run("tx-1"));
    assertEquals(3, processor.attempts.get());
  }

  @Test
  void stopsRetryingWhenTheTwoMinuteBudgetRunsOut() {
    Processor processor = new Processor(1000);
    PaymentAuthWorkflow workflow = stub(PaymentAuthWorkflow.class, processor);

    assertSlaBreached(assertThrows(WorkflowFailedException.class, () -> workflow.run("tx-1")));
    assertTrue(processor.attempts.get() > 2 && processor.attempts.get() < 20);
  }

  @Test
  void enforcesAShortSlaWithoutAPerAttemptTimeout() {
    Processor processor = new Processor(1000);
    ShortSlaPaymentAuthWorkflow workflow = stub(ShortSlaPaymentAuthWorkflow.class, processor);

    assertSlaBreached(assertThrows(WorkflowFailedException.class, () -> workflow.run("tx-1")));
    assertTrue(processor.attempts.get() > 2 && processor.attempts.get() < 20);
  }
}
