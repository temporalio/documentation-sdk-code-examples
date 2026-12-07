package io.temporal.docs.designpatterns.polling;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * A stand-in for the external service the polling examples check. It reports PENDING until a set
 * number of checks, then COMPLETED.
 */
public class ExternalService {
  private final AtomicInteger calls = new AtomicInteger();
  private final int completeAfter;

  public ExternalService(int completeAfter) {
    this.completeAfter = completeAfter;
  }

  public String checkStatus() {
    return calls.incrementAndGet() >= completeAfter ? "COMPLETED" : "PENDING";
  }

  public int calls() {
    return calls.get();
  }
}
