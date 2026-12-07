package io.temporal.docs.designpatterns.pickfirst;

import io.temporal.activity.ActivityOptions;
import io.temporal.workflow.Async;
import io.temporal.workflow.CancellationScope;
import io.temporal.workflow.Promise;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

// @@@SNIPSTART java-pattern-pick-first-workflow
public class PickFirstWorkflowImpl implements PickFirstWorkflow {

  private final SampleActivities activities =
      Workflow.newActivityStub(
          SampleActivities.class,
          ActivityOptions.newBuilder()
              .setStartToCloseTimeout(Duration.ofMinutes(2))
              .setHeartbeatTimeout(Duration.ofSeconds(10))
              .build());

  @Override
  public String pickFirst() {
    List<Promise<String>> results = new ArrayList<>();

    CancellationScope scope =
        Workflow.newCancellationScope(
            () -> {
              results.add(Async.function(activities::sampleActivity, "option1"));
              results.add(Async.function(activities::sampleActivity, "option2"));
            });

    scope.run();

    String firstResponse = Promise.anyOf(results).get();

    scope.cancel();

    return firstResponse;
  }
}
// @@@SNIPEND
