package io.temporal.docs.designpatterns.downstreamratelimiting;

// @@@SNIPSTART java-pattern-downstream-rate-limiting-activity
public class RateLimitedActivitiesImpl implements RateLimitedActivities {
  private final DownstreamApi downstreamApi = DownstreamApi.INSTANCE;

  @Override
  public String callApi(String input) {
    return downstreamApi.call(input);
  }
}
// @@@SNIPEND
