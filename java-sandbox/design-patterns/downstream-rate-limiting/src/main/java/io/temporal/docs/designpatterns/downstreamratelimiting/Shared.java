package io.temporal.docs.designpatterns.downstreamratelimiting;

public final class Shared {
  public static final String WORKFLOW_TASK_QUEUE = "downstream-rate-limiting";
  public static final String RATE_LIMITED_TASK_QUEUE = "rate-limited-tq";

  private Shared() {}
}
