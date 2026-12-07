package io.temporal.docs.designpatterns.fastslowretries;

import io.temporal.activity.ActivityInterface;

@ActivityInterface
public interface DownstreamActivities {
  /** Calls a downstream system that sometimes has brief errors and sometimes long outages. */
  String callDownstream(String request);
}
