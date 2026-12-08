package io.temporal.docs.designpatterns.downstreamratelimiting;

import java.util.ArrayList;
import java.util.List;

/** Stands in for a downstream service with a requests-per-second limit. */
public class DownstreamApi {
  public static final DownstreamApi INSTANCE = new DownstreamApi();

  // When each request arrived, from System.nanoTime().
  private final List<Long> requestTimes = new ArrayList<>();

  public synchronized String call(String input) {
    requestTimes.add(System.nanoTime());
    return "response to " + input;
  }

  public synchronized List<Long> requestTimes() {
    return new ArrayList<>(requestTimes);
  }

  public synchronized void reset() {
    requestTimes.clear();
  }
}
