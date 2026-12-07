package io.temporal.docs.designpatterns.pickfirst;

import io.temporal.activity.ActivityInterface;

@ActivityInterface
public interface SampleActivities {
  String sampleActivity(String branchID);
}
