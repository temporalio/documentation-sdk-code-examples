package io.temporal.docs.designpatterns.slidingwindow;

import java.util.List;

public class SlidingWindowInput {
  public List<String> recordIds;
  public int windowSize = Shared.WINDOW_SIZE;
  // The next record to start a child for.
  public int startIndex;
  // Records completed across all runs.
  public int totalProcessed;
  // Children started by earlier runs that haven't signaled yet.
  public int active;

  public SlidingWindowInput() {}

  public SlidingWindowInput(List<String> recordIds, int windowSize) {
    this(recordIds, windowSize, 0, 0, 0);
  }

  public SlidingWindowInput(
      List<String> recordIds, int windowSize, int startIndex, int totalProcessed, int active) {
    this.recordIds = recordIds;
    this.windowSize = windowSize;
    this.startIndex = startIndex;
    this.totalProcessed = totalProcessed;
    this.active = active;
  }
}
