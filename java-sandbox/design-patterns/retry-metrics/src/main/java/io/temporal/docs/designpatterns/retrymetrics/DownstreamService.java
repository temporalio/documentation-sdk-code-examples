package io.temporal.docs.designpatterns.retrymetrics;

import java.util.concurrent.atomic.AtomicInteger;

/** A stand-in for the downstream service: fails a set number of times, then succeeds. */
public class DownstreamService {
  public record Response(String data) {
    public String getData() {
      return data;
    }
  }

  private final int failures;
  private final AtomicInteger calls = new AtomicInteger();

  public DownstreamService(int failures) {
    this.failures = failures;
  }

  public Response call(String endpoint) {
    if (calls.incrementAndGet() <= failures) {
      throw new IllegalStateException(endpoint + " unavailable");
    }
    return new Response("response from " + endpoint);
  }
}
