package io.temporal.docs.designpatterns.pickfirst;

import io.temporal.activity.Activity;

// @@@SNIPSTART java-pattern-pick-first-activity
public class SampleActivityImpl implements SampleActivities {

  @Override
  public String sampleActivity(String branchID) {
    for (int elapsed = 0; elapsed < 60; elapsed++) {
      try {
        Thread.sleep(1000);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw Activity.wrap(e);
      }
      Activity.getExecutionContext().heartbeat("status-report");
      // Heartbeat throws ActivityCanceledException if cancellation was requested
    }
    return "Branch " + branchID + " completed";
  }
}
// @@@SNIPEND
