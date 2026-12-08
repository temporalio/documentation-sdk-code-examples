package io.temporal.docs.designpatterns.downstreamratelimiting;

// @@@SNIPSTART java-pattern-downstream-rate-limiting-activity-interface
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;

@ActivityInterface
public interface RateLimitedActivities {
  @ActivityMethod
  String callApi(String input);
}
// @@@SNIPEND
