package io.temporal.docs.designpatterns.parallelexecution;

import io.temporal.activity.ActivityInterface;

@ActivityInterface
public interface ProcessingActivity {
  String process(String item);
}
