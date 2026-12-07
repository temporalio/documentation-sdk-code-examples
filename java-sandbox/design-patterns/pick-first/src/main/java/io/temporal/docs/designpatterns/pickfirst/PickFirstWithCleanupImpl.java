package io.temporal.docs.designpatterns.pickfirst;

import io.temporal.activity.ActivityCancellationType;
import io.temporal.activity.ActivityOptions;
import io.temporal.failure.ActivityFailure;
import io.temporal.failure.CanceledFailure;
import io.temporal.workflow.Async;
import io.temporal.workflow.CancellationScope;
import io.temporal.workflow.Promise;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

// @@@SNIPSTART java-pattern-pick-first-with-cleanup
public class PickFirstWithCleanupImpl implements PickFirstWithCleanupWorkflow {

  private final SampleActivities activities =
      Workflow.newActivityStub(
          SampleActivities.class,
          ActivityOptions.newBuilder()
              .setStartToCloseTimeout(Duration.ofMinutes(2))
              .setHeartbeatTimeout(Duration.ofSeconds(10))
              .setCancellationType(ActivityCancellationType.WAIT_CANCELLATION_COMPLETED)
              .build());

  @Override
  public String pickFirst() {
    List<Promise<String>> results = new ArrayList<>();

    CancellationScope scope =
        Workflow.newCancellationScope(
            () -> {
              results.add(Async.function(activities::sampleActivity, "branch1"));
              results.add(Async.function(activities::sampleActivity, "branch2"));
            });

    scope.run();

    String firstResponse = Promise.anyOf(results).get();

    scope.cancel();

    // Wait for all activities to finish cancellation
    for (Promise<String> activityResult : results) {
      try {
        activityResult.get();
      } catch (ActivityFailure e) {
        if (!(e.getCause() instanceof CanceledFailure)) {
          throw e;
        }
      }
    }

    return firstResponse;
  }
}
// @@@SNIPEND
