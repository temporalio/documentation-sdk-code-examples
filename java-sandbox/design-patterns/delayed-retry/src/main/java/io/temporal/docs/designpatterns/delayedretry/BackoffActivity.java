package io.temporal.docs.designpatterns.delayedretry;

import io.temporal.activity.ActivityInterface;

@ActivityInterface
public interface BackoffActivity {
  String process(String input);
}
