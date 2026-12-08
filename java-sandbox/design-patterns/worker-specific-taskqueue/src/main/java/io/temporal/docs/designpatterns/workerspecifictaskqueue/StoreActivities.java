package io.temporal.docs.designpatterns.workerspecifictaskqueue;

// @@@SNIPSTART java-pattern-worker-specific-taskqueue-result
import io.temporal.activity.ActivityInterface;

@ActivityInterface
public interface StoreActivities {

  record TaskQueueFileNamePair(String hostTaskQueue, String fileName) {}

  TaskQueueFileNamePair download(String source);

  String process(String fileName);

  void upload(String fileName, String destination);
}
// @@@SNIPEND
