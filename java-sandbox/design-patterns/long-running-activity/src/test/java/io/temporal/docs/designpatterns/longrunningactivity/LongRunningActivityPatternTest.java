package io.temporal.docs.designpatterns.longrunningactivity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.temporal.activity.ActivityOptions;
import io.temporal.common.converter.DataConverter;
import io.temporal.common.converter.DefaultDataConverter;
import io.temporal.failure.CanceledFailure;
import io.temporal.testing.TestActivityEnvironment;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LongRunningActivityPatternTest {
  @TempDir Path dir;

  private TestActivityEnvironment env;
  private final List<String> processed = new ArrayList<>();
  private final List<Integer> heartbeats = new ArrayList<>();

  private static final ActivityOptions OPTIONS =
      ActivityOptions.newBuilder()
          .setStartToCloseTimeout(Duration.ofMinutes(1))
          .setHeartbeatTimeout(Duration.ofSeconds(10))
          .build();

  @BeforeEach
  void setUp() {
    env = TestActivityEnvironment.newInstance();
    env.setActivityHeartbeatListener(
        Object.class,
        details -> {
          if (details instanceof Integer line) {
            heartbeats.add(line);
          }
        });
  }

  @AfterEach
  void tearDown() {
    env.close();
  }

  /** Writes a file with n numbered lines and returns its path. */
  private String writeFile(int n) throws IOException {
    Path path = dir.resolve("data-" + n + ".txt");
    Files.writeString(
        path,
        IntStream.range(0, n).mapToObj(i -> "line-" + i + "\n").collect(Collectors.joining()));
    return path.toString();
  }

  @Test
  void progressHeartbeatsEveryHundredLines() throws IOException {
    env.registerActivitiesImplementations(
        new io.temporal.docs.designpatterns.longrunningactivity.progress.FileProcessingActivityImpl() {
          @Override
          protected void processLine(String line) {
            processed.add(line);
          }
        });

    env.newActivityStub(FileProcessingActivity.class, OPTIONS).processLargeFile(writeFile(250));

    assertEquals(250, processed.size());
    // Heartbeats are throttled, so only the first one is guaranteed to be recorded.
    assertEquals(100, heartbeats.get(0));
  }

  @Test
  void progressResumesFromTheLastHeartbeat() throws IOException {
    env.registerActivitiesImplementations(
        new io.temporal.docs.designpatterns.longrunningactivity.progress.FileProcessingActivityImpl() {
          @Override
          protected void processLine(String line) {
            processed.add(line);
          }
        });
    env.setHeartbeatDetails(200);

    env.newActivityStub(FileProcessingActivity.class, OPTIONS).processLargeFile(writeFile(250));

    assertEquals(50, processed.size());
    assertEquals("line-200", processed.get(0));
  }

  @Test
  void cancellationRunsCleanupAndRethrows() throws IOException {
    List<Boolean> cleanedUp = new ArrayList<>();
    env.registerActivitiesImplementations(
        new io.temporal.docs.designpatterns.longrunningactivity.cancellation.FileProcessingActivityImpl() {
          @Override
          protected void processLine(String line) {
            processed.add(line);
            if (processed.size() == 5) {
              env.requestCancelActivity();
            }
            sleep(Duration.ofMillis(10));
          }

          @Override
          protected void cleanupResources() {
            cleanedUp.add(true);
          }
        });
    String path = writeFile(1000);
    // A short heartbeat timeout shortens heartbeat throttling, so the cancellation arrives quickly.
    FileProcessingActivity activity =
        env.newActivityStub(
            FileProcessingActivity.class,
            ActivityOptions.newBuilder(OPTIONS).setHeartbeatTimeout(Duration.ofSeconds(1)).build());

    // The Activity test environment reports the cancellation as a CanceledFailure.
    assertThrows(CanceledFailure.class, () -> activity.processLargeFile(path));
    assertEquals(List.of(true), cleanedUp);
    assertTrue(processed.size() < 1000);
  }

  private static void sleep(Duration duration) {
    try {
      Thread.sleep(duration.toMillis());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  @Test
  void progressStateSurvivesTheDataConverter() {
    // Heartbeat details reach the next attempt through the data converter, as JSON.
    BatchProcessingActivityImpl.ProgressState state = new BatchProcessingActivityImpl.ProgressState();
    state.processedCount = 1;
    state.failedCount = 1;
    state.lastProcessedId = "b";
    DataConverter converter = DefaultDataConverter.newDefaultInstance();

    BatchProcessingActivityImpl.ProgressState decoded =
        converter.fromPayload(
            converter.toPayload(state).get(),
            BatchProcessingActivityImpl.ProgressState.class,
            BatchProcessingActivityImpl.ProgressState.class);

    assertEquals(1, decoded.processedCount);
    assertEquals(1, decoded.failedCount);
    assertEquals("b", decoded.lastProcessedId);
  }

  @Test
  void batchCountsProcessedAndFailedItems() {
    assertEquals(new BatchResult(3, 1), runBatch(null));
  }

  @Test
  void batchResumesAfterTheLastProcessedId() {
    // The previous attempt got through "b", with one success and one failure.
    BatchProcessingActivityImpl.ProgressState saved = new BatchProcessingActivityImpl.ProgressState();
    saved.processedCount = 1;
    saved.failedCount = 1;
    saved.lastProcessedId = "b";

    assertEquals(new BatchResult(3, 1), runBatch(saved));
  }

  private BatchResult runBatch(Object heartbeatDetails) {
    env.registerActivitiesImplementations(
        new BatchProcessingActivityImpl() {
          @Override
          protected void processItem(String itemId) {
            if (itemId.equals("b")) {
              throw new RuntimeException("item b failed");
            }
          }
        });
    if (heartbeatDetails != null) {
      env.setHeartbeatDetails(heartbeatDetails);
    }
    return env.newActivityStub(BatchProcessingActivity.class, OPTIONS)
        .processBatch(List.of("a", "b", "c", "d"));
  }
}
