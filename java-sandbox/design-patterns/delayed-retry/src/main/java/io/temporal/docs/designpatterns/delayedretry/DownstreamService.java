package io.temporal.docs.designpatterns.delayedretry;

import java.util.concurrent.atomic.AtomicInteger;

/** A stand-in for the downstream service: fails a set number of times, then succeeds. */
public class DownstreamService {
  private final int failures;
  private final AtomicInteger calls = new AtomicInteger();

  public DownstreamService(int failures) {
    this.failures = failures;
  }

  public String call(String input) throws ServiceUnavailableException {
    if (calls.incrementAndGet() <= failures) {
      throw new ServiceUnavailableException("service unavailable");
    }
    return "processed " + input;
  }
}
