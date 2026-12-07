package io.temporal.docs.designpatterns.longrunningactivity;

import io.temporal.activity.ActivityInterface;

// @@@SNIPSTART java-pattern-long-running-activity-interface
@ActivityInterface
public interface FileProcessingActivity {
  void processLargeFile(String filePath);
}
// @@@SNIPEND
