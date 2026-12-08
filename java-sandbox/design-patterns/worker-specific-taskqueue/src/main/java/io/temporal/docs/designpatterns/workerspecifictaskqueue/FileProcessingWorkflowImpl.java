package io.temporal.docs.designpatterns.workerspecifictaskqueue;

// @@@SNIPSTART java-pattern-worker-specific-taskqueue-workflow
import io.temporal.activity.ActivityOptions;
import io.temporal.failure.ActivityFailure;
import io.temporal.workflow.Workflow;
import java.time.Duration;

public class FileProcessingWorkflowImpl implements FileProcessingWorkflow {
  private static final int MAX_ATTEMPTS = 5;

  private final StoreActivities defaultTaskQueueActivities;

  public FileProcessingWorkflowImpl() {
    ActivityOptions defaultOptions =
        ActivityOptions.newBuilder().setStartToCloseTimeout(Duration.ofSeconds(20)).build();
    this.defaultTaskQueueActivities =
        Workflow.newActivityStub(StoreActivities.class, defaultOptions);
  }

  @Override
  public void processFile(String source, String destination) {
    // Retry the whole sequence, so a failed host is replaced by whichever
    // Worker picks up the next download.
    for (int attempt = 1; ; attempt++) {
      try {
        processFileOnce(source, destination);
        return;
      } catch (ActivityFailure e) {
        if (attempt == MAX_ATTEMPTS) {
          throw e;
        }
        Workflow.getLogger(FileProcessingWorkflowImpl.class)
            .warn("Attempt " + attempt + " failed, retrying on another host");
      }
    }
  }

  private void processFileOnce(String source, String destination) {
    // @@@SNIPSTART java-pattern-worker-specific-taskqueue-switch
    StoreActivities.TaskQueueFileNamePair downloaded = defaultTaskQueueActivities.download(source);

    ActivityOptions hostOptions =
        ActivityOptions.newBuilder()
            .setTaskQueue(downloaded.hostTaskQueue())
            .setScheduleToStartTimeout(Duration.ofSeconds(10))
            .setStartToCloseTimeout(Duration.ofSeconds(20))
            .build();
    StoreActivities hostSpecificActivities =
        Workflow.newActivityStub(StoreActivities.class, hostOptions);

    String processed = hostSpecificActivities.process(downloaded.fileName());
    hostSpecificActivities.upload(processed, destination);
    // @@@SNIPEND java-pattern-worker-specific-taskqueue-switch
  }
}
// @@@SNIPEND java-pattern-worker-specific-taskqueue-workflow
