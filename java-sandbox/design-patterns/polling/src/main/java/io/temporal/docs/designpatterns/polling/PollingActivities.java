package io.temporal.docs.designpatterns.polling;

import io.temporal.activity.ActivityInterface;

// @@@SNIPSTART java-pattern-polling-activities-interface
@ActivityInterface
public interface PollingActivities {
  String doPoll();
}
// @@@SNIPEND
