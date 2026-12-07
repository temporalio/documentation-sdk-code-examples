package io.temporal.docs.designpatterns.delayedretry;

// @@@SNIPSTART java-pattern-delayed-retry-attempt-proportional
import io.temporal.activity.Activity;
import io.temporal.failure.ApplicationFailure;
import java.time.Duration;

public class BackoffActivityImpl implements BackoffActivity {
  private final DownstreamService downstreamService;

  public BackoffActivityImpl(DownstreamService downstreamService) {
    this.downstreamService = downstreamService;
  }

  @Override
  public String process(String input) {
    int attempt = Activity.getExecutionContext().getInfo().getAttempt();

    try {
      return downstreamService.call(input);
    } catch (ServiceUnavailableException e) {
      // Custom delay: 3 seconds × attempt number (3s, 6s, 9s, …)
      throw ApplicationFailure.newFailureWithCauseAndDelay(
          "Service unavailable on attempt " + attempt,
          "ServiceUnavailable",
          e,
          Duration.ofSeconds(3L * attempt));
    }
  }
}
// @@@SNIPEND
