package io.temporal.docs.designpatterns.retrymetrics;

import io.temporal.activity.ActivityInterface;

@ActivityInterface
public interface CallDownstreamActivity {
  String callDownstreamService(String endpoint);
}
