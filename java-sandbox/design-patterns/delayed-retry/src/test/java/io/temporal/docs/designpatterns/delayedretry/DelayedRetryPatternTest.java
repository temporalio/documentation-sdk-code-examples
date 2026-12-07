package io.temporal.docs.designpatterns.delayedretry;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.temporal.client.WorkflowOptions;
import io.temporal.testing.TestEnvironmentOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DelayedRetryPatternTest {
  private static final String TASK_QUEUE = "delayed-retry";

  private TestWorkflowEnvironment testEnv;
  private final List<Long> started = new CopyOnWriteArrayList<>();
  private final DownstreamService downstream = new DownstreamService(2);

  @BeforeEach
  void setUp() {
    // Without time skipping, so the delays between attempts can be measured in real time.
    testEnv =
        TestWorkflowEnvironment.newInstance(
            TestEnvironmentOptions.newBuilder().setUseTimeskipping(false).build());
    Worker worker = testEnv.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(ApiWorkflowImpl.class, ProcessWorkflow.Impl.class);
    // Wrap the Activities to record when each attempt started.
    RateLimitedActivity rateLimited = new RateLimitedActivityImpl(new ApiClient());
    BackoffActivity backoff = new BackoffActivityImpl(downstream);
    worker.registerActivitiesImplementations(
        (RateLimitedActivity)
            endpoint -> {
              started.add(System.currentTimeMillis());
              return rateLimited.callApi(endpoint);
            },
        (BackoffActivity)
            input -> {
              started.add(System.currentTimeMillis());
              return backoff.process(input);
            });
    testEnv.start();
  }

  @AfterEach
  void tearDown() {
    testEnv.close();
  }

  private <T> T stub(Class<T> type) {
    return testEnv
        .getWorkflowClient()
        .newWorkflowStub(
            type,
            WorkflowOptions.newBuilder()
                .setTaskQueue(TASK_QUEUE)
                .setWorkflowId("retry-" + UUID.randomUUID())
                .build());
  }

  /** The whole seconds between attempts. */
  private List<Long> delays() {
    List<Long> delays = new ArrayList<>();
    for (int i = 1; i < started.size(); i++) {
      delays.add(Math.round((started.get(i) - started.get(i - 1)) / 1000.0));
    }
    return delays;
  }

  @Test
  void retryAfterHeaderSetsTheNextRetryDelay() {
    String endpoint = "https://api.example.com/rate-limited/5";
    assertEquals("response from " + endpoint, stub(ApiWorkflow.class).run(endpoint));
    assertEquals(List.of(5L), delays(), "not the RetryOptions' 1 second");
  }

  @Test
  void withoutTheHeaderTheRetryOptionsIntervalApplies() {
    String endpoint = "https://api.example.com/rate-limited";
    assertEquals("response from " + endpoint, stub(ApiWorkflow.class).run(endpoint));
    assertEquals(List.of(1L), delays());
  }

  @Test
  void delayGrowsWithTheAttemptNumber() {
    assertEquals("processed job-1", stub(ProcessWorkflow.class).run("job-1"));
    assertEquals(List.of(3L, 6L), delays());
  }
}
