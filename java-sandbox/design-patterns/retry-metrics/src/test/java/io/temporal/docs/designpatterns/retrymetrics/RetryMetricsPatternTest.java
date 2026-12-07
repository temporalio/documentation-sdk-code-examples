package io.temporal.docs.designpatterns.retrymetrics;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.uber.m3.tally.Buckets;
import com.uber.m3.tally.Capabilities;
import com.uber.m3.tally.CapableOf;
import com.uber.m3.tally.RootScopeBuilder;
import com.uber.m3.tally.Scope;
import com.uber.m3.tally.StatsReporter;
import io.temporal.client.WorkflowOptions;
import io.temporal.testing.TestEnvironmentOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;

class RetryMetricsPatternTest {
  /** Records counter reports, so tests can read what the Activities emit. */
  static class RecordingReporter implements StatsReporter {
    record Report(String name, Map<String, String> tags, long value) {}

    final List<Report> counters = new CopyOnWriteArrayList<>();

    long total(String name) {
      return counters.stream().filter(r -> r.name().equals(name)).mapToLong(Report::value).sum();
    }

    @Override
    public void reportCounter(String name, Map<String, String> tags, long value) {
      counters.add(new Report(name, tags, value));
    }

    @Override
    public void reportGauge(String name, Map<String, String> tags, double value) {}

    @Override
    public void reportTimer(
        String name, Map<String, String> tags, com.uber.m3.util.Duration interval) {}

    @Override
    public void reportHistogramValueSamples(
        String name,
        Map<String, String> tags,
        Buckets buckets,
        double bucketLowerBound,
        double bucketUpperBound,
        long samples) {}

    @Override
    public void reportHistogramDurationSamples(
        String name,
        Map<String, String> tags,
        Buckets buckets,
        com.uber.m3.util.Duration bucketLowerBound,
        com.uber.m3.util.Duration bucketUpperBound,
        long samples) {}

    @Override
    public Capabilities capabilities() {
      return CapableOf.REPORTING;
    }

    @Override
    public void flush() {}

    @Override
    public void close() {}
  }

  /** Runs the Workflow with the given Activity and returns its result and the reported counters. */
  private static String run(CallDownstreamActivity activity, RecordingReporter reporter)
      throws Exception {
    Scope scope =
        new RootScopeBuilder()
            .reporter(reporter)
            .reportEvery(com.uber.m3.util.Duration.ofMillis(10));
    try (TestWorkflowEnvironment env =
        TestWorkflowEnvironment.newInstance(
            TestEnvironmentOptions.newBuilder().setMetricsScope(scope).build())) {
      Worker worker = env.newWorker("retry-metrics");
      worker.registerWorkflowImplementationTypes(MonitoredRetryWorkflowImpl.class);
      worker.registerActivitiesImplementations(activity);
      env.start();
      return env.getWorkflowClient()
          .newWorkflowStub(
              MonitoredRetryWorkflow.class,
              WorkflowOptions.newBuilder()
                  .setTaskQueue("retry-metrics")
                  .setWorkflowId("metrics-" + UUID.randomUUID())
                  .build())
          .run("/payments");
    } finally {
      // Closing the scope flushes the buffered metrics to the reporter.
      scope.close();
    }
  }

  @Test
  void counterIncrementsOnEachAttemptPastTheThreshold() throws Exception {
    RecordingReporter reporter = new RecordingReporter();
    // Attempts 1-7 fail, attempt 8 succeeds.
    String result = run(new CallDownstreamActivityImpl(new DownstreamService(7)), reporter);

    assertEquals("response from /payments", result);
    // Attempts 6, 7, and 8 are past the threshold of 5.
    assertEquals(3, reporter.total("HighActivityErrorCount"));
  }

  @Test
  void noCounterAtOrBelowTheThreshold() throws Exception {
    RecordingReporter reporter = new RecordingReporter();
    run(new CallDownstreamActivityImpl(new DownstreamService(4)), reporter);

    assertEquals(0, reporter.total("HighActivityErrorCount"));
  }

  @Test
  void tagsIdentifyTheActivityAndEndpoint() throws Exception {
    RecordingReporter reporter = new RecordingReporter();
    // Attempt 6 succeeds and emits one increment.
    run(new TaggedCallDownstreamActivityImpl(new DownstreamService(5)), reporter);

    List<RecordingReporter.Report> reports =
        reporter.counters.stream().filter(r -> r.name().equals("HighActivityErrorCount")).toList();
    assertEquals(1, reports.stream().mapToLong(RecordingReporter.Report::value).sum());
    Map<String, String> tags = reports.get(0).tags();
    assertEquals("CallDownstreamService", tags.get("activity_type"));
    assertEquals("/payments", tags.get("endpoint"));
  }
}
