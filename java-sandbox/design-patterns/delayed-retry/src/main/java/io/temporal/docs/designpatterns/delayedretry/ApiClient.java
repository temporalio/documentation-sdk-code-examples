package io.temporal.docs.designpatterns.delayedretry;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A stand-in for an HTTP client. An endpoint ending in "/rate-limited/<seconds>" returns 429 with
 * that Retry-After on its first call, "/rate-limited" returns 429 without the header on its first
 * call, and every other call returns 200.
 */
public class ApiClient {
  private final Map<String, Integer> calls = new ConcurrentHashMap<>();

  public ApiResponse get(String endpoint) {
    int count = calls.merge(endpoint, 1, Integer::sum);
    String[] parts = endpoint.split("/");
    for (int i = 0; i < parts.length; i++) {
      if (parts[i].equals("rate-limited") && count == 1) {
        Map<String, String> headers =
            i + 1 < parts.length ? Map.of("Retry-After", parts[i + 1]) : Map.of();
        return new ApiResponse(429, headers, "");
      }
    }
    return new ApiResponse(200, Map.of(), "response from " + endpoint);
  }
}
