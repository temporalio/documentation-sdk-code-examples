package io.temporal.docs.designpatterns.eventaccumulator;

import java.time.Duration;

public final class Shared {
  /** The inactivity window: the Workflow processes its batch when no Signal arrives for this long. */
  public static final Duration MAX_AWAIT_TIME = Duration.ofSeconds(10);

  /** One event. orderId is the bucket key and itemId the deduplication key. */
  public record OrderItem(String orderId, String itemId) {}

  private Shared() {}
}
