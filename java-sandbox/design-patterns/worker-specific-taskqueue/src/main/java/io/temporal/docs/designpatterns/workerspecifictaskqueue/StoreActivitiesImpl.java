package io.temporal.docs.designpatterns.workerspecifictaskqueue;

// @@@SNIPSTART java-pattern-worker-specific-taskqueue-activities
import io.temporal.failure.ApplicationFailure;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

public class StoreActivitiesImpl implements StoreActivities {
  private final String hostSpecificTaskQueue;
  // Stands in for this host's local disk.
  private final Path localDir;

  public StoreActivitiesImpl(String hostSpecificTaskQueue) {
    this.hostSpecificTaskQueue = hostSpecificTaskQueue;
    try {
      this.localDir = Files.createTempDirectory("file-processing-");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Override
  public TaskQueueFileNamePair download(String source) {
    // A unique name, so concurrent Workflows don't overwrite each other's files.
    Path localFile = localDir.resolve(UUID.randomUUID() + "-" + Path.of(source).getFileName());
    try {
      Files.copy(Path.of(source), localFile);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return new TaskQueueFileNamePair(hostSpecificTaskQueue, localFile.toString());
  }

  @Override
  public String process(String fileName) {
    Path processed = Path.of(fileName + ".processed");
    try {
      Files.writeString(processed, Files.readString(requireLocal(fileName)).toUpperCase());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return processed.toString();
  }

  @Override
  public void upload(String fileName, String destination) {
    try {
      Files.copy(requireLocal(fileName), Path.of(destination));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private Path requireLocal(String fileName) {
    Path file = Path.of(fileName);
    if (!localDir.equals(file.getParent())) {
      throw ApplicationFailure.newNonRetryableFailure(
          fileName + " is not on this host", "FileNotOnHost");
    }
    return file;
  }
}
// @@@SNIPEND
