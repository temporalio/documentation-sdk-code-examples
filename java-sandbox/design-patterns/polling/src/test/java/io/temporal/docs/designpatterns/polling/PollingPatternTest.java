package io.temporal.docs.designpatterns.polling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.temporal.activity.Activity;
import io.temporal.api.history.v1.HistoryEvent;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PollingPatternTest {
  private TestWorkflowEnvironment testEnv;
  private WorkflowClient client;

  /** Records the highest attempt number of the wrapped Activity. */
  static class CountingActivities implements PollingActivities {
    private final PollingActivities delegate;
    final AtomicInteger attempts = new AtomicInteger();

    CountingActivities(PollingActivities delegate) {
      this.delegate = delegate;
    }

    @Override
    public String doPoll() {
      attempts.accumulateAndGet(Activity.getExecutionContext().getInfo().getAttempt(), Math::max);
      return delegate.doPoll();
    }
  }

  @BeforeEach
  void setUp() {
    testEnv = TestWorkflowEnvironment.newInstance();
    client = testEnv.getWorkflowClient();
  }

  @AfterEach
  void tearDown() {
    testEnv.close();
  }

  private String run(Class<?> workflowImpl, String taskQueue, Object activities, Class<?>... more) {
    Worker worker = testEnv.newWorker(taskQueue);
    worker.registerWorkflowImplementationTypes(workflowImpl);
    for (Class<?> extra : more) {
      worker.registerWorkflowImplementationTypes(extra);
    }
    worker.registerActivitiesImplementations(activities);
    testEnv.start();
    return client
        .newWorkflowStub(
            PollingWorkflow.class,
            WorkflowOptions.newBuilder().setTaskQueue(taskQueue).setWorkflowId(taskQueue).build())
        .exec();
  }

  @Test
  void frequentPollingLoopsInsideOneActivityAttempt() {
    ExternalService service = new ExternalService(3);
    CountingActivities activities =
        new CountingActivities(new FrequentPollingActivityImpl(service));

    assertEquals(
        "COMPLETED", run(FrequentPollingWorkflowImpl.class, "polling-frequent", activities));
    assertEquals(3, service.calls());
    assertEquals(1, activities.attempts.get());
  }

  @Test
  void infrequentPollingChecksOncePerRetryAttempt() {
    ExternalService service = new ExternalService(3);
    CountingActivities activities =
        new CountingActivities(new InfrequentPollingActivityImpl(service));
    long start = testEnv.currentTimeMillis();

    assertEquals(
        "COMPLETED", run(InfrequentPollingWorkflowImpl.class, "polling-infrequent", activities));
    assertEquals(3, activities.attempts.get());
    // Two 60-second retry intervals.
    assertTrue(testEnv.currentTimeMillis() - start >= Duration.ofMinutes(2).toMillis());
  }

  @Test
  void periodicChildContinuesAsNewAfterTenAttempts() {
    ExternalService service = new ExternalService(12);

    assertEquals(
        "COMPLETED",
        run(
            PeriodicPollingWorkflowImpl.class,
            "polling-periodic",
            new PeriodicPollingActivityImpl(service),
            PeriodicPollingChildWorkflowImpl.class));
    assertEquals(12, service.calls());

    // The child's last run was started by Continue-As-New from an earlier run.
    HistoryEvent started = client.fetchHistory("ChildWorkflowPoll").getEvents().get(0);
    assertFalse(
        started
            .getWorkflowExecutionStartedEventAttributes()
            .getContinuedExecutionRunId()
            .isEmpty());
  }
}
