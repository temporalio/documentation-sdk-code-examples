package io.temporal.docs.designpatterns.slidingwindow;

import io.temporal.activity.ActivityInterface;

@ActivityInterface
public interface Activities {
  /** Processes one record. Make it idempotent: it can run more than once. */
  void processRecord(String recordId);
}
