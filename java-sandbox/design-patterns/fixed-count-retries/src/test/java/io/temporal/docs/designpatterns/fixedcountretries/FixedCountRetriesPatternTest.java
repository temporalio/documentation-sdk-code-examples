package io.temporal.docs.designpatterns.fixedcountretries;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.temporal.api.enums.v1.RetryState;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowFailedException;
import io.temporal.client.WorkflowOptions;
import io.temporal.failure.ActivityFailure;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class FixedCountRetriesPatternTest {
  private static final String TASK_QUEUE = "fixed-count-retries";
  private TestWorkflowEnvironment testEnv;

  /** Stand-ins for the Activities that fail a set number of times and count attempts. */
  static class Api implements PaymentActivities {
    private final int failures;
    final AtomicInteger attempts = new AtomicInteger();

    Api(int failures) {
      this.failures = failures;
    }

    private String call(String result) {
      if (attempts.incrementAndGet() <= failures) {
        throw new RuntimeException("API unavailable");
      }
      return result;
    }

    @Override
    public String chargePaymentApi(String orderId) {
      return call("Charged order " + orderId);
    }

    @Override
    public String sendWelcomeEmail(String userId) {
      return call("Welcome email sent to " + userId);
    }
  }

  @AfterEach
  void tearDown() {
    testEnv.close();
  }

  private <T> T stub(Class<T> type, Api api) {
    testEnv = TestWorkflowEnvironment.newInstance();
    Worker worker = testEnv.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(PaymentWorkflowImpl.class, WelcomeWorkflowImpl.class);
    worker.registerActivitiesImplementations(api);
    testEnv.start();
    return testEnv
        .getWorkflowClient()
        .newWorkflowStub(
            type,
            WorkflowOptions.newBuilder()
                .setTaskQueue(TASK_QUEUE)
                .setWorkflowId("retries-" + UUID.randomUUID())
                .build());
  }

  @Test
  void paymentSucceedsWithinTheCap() {
    Api api = new Api(2);
    assertEquals("Charged order o-1", stub(PaymentWorkflow.class, api).run("o-1"));
    assertEquals(3, api.attempts.get());
  }

  @Test
  void paymentStopsAfterThreeAttempts() {
    Api api = new Api(100);
    PaymentWorkflow workflow = stub(PaymentWorkflow.class, api);

    WorkflowFailedException err = assertThrows(WorkflowFailedException.class, () -> workflow.run("o-2"));

    assertTrue(err.getCause() instanceof ActivityFailure, String.valueOf(err.getCause()));
    assertEquals(
        RetryState.RETRY_STATE_MAXIMUM_ATTEMPTS_REACHED,
        ((ActivityFailure) err.getCause()).getRetryState());
    assertEquals(3, api.attempts.get());
  }

  @Test
  void welcomeEmailIsNotRetried() {
    Api api = new Api(1);
    WelcomeWorkflow workflow = stub(WelcomeWorkflow.class, api);

    assertThrows(WorkflowFailedException.class, () -> workflow.run("user-1"));
    assertEquals(1, api.attempts.get());
  }
}
