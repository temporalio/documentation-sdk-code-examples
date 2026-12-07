package io.temporal.docs.designpatterns.slidingwindow;

public final class Shared {
  public static final String TASK_QUEUE = "sliding-window";
  public static final String COMPLETION_SIGNAL = "recordCompleted";
  // Concurrent child Workflows. Each in-flight child counts toward the parent's
  // 2,000 pending-actions limit.
  public static final int WINDOW_SIZE = 50;

  private Shared() {}
}
