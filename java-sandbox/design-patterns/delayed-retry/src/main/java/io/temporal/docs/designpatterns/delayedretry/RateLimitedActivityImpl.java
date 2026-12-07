package io.temporal.docs.designpatterns.delayedretry;

// @@@SNIPSTART java-pattern-delayed-retry-rate-limited
import io.temporal.failure.ApplicationFailure;
import java.time.Duration;

public class RateLimitedActivityImpl implements RateLimitedActivity {
  private final ApiClient httpClient;

  public RateLimitedActivityImpl(ApiClient httpClient) {
    this.httpClient = httpClient;
  }

  @Override
  public String callApi(String endpoint) {
    ApiResponse response = httpClient.get(endpoint);

    if (response.getStatusCode() == 429) {
      int retryAfterSeconds = response.getHeaderInt("Retry-After", 0);
      if (retryAfterSeconds > 0) {
        throw ApplicationFailure.newFailureWithCauseAndDelay(
            "Rate limited — retrying after " + retryAfterSeconds + "s",
            "RateLimitError",
            null,
            Duration.ofSeconds(retryAfterSeconds));
      }
      throw ApplicationFailure.newFailure(
          "Rate limited — retrying per RetryPolicy", "RateLimitError");
    }

    return response.getBody();
  }
}
// @@@SNIPEND
