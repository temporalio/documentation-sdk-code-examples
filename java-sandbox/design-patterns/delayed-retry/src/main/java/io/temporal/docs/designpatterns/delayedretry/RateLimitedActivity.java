package io.temporal.docs.designpatterns.delayedretry;

import io.temporal.activity.ActivityInterface;

@ActivityInterface
public interface RateLimitedActivity {
  String callApi(String endpoint);
}
