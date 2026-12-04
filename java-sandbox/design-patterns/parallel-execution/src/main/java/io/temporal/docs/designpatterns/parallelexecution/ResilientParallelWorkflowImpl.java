package io.temporal.docs.designpatterns.parallelexecution;

import io.temporal.activity.ActivityOptions;
import io.temporal.failure.ActivityFailure;
import io.temporal.workflow.Async;
import io.temporal.workflow.Promise;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

// @@@SNIPSTART java-pattern-parallel-execution-error-handling
public class ResilientParallelWorkflowImpl implements ResilientParallelWorkflow {
  private final ProcessingActivity activity =
      Workflow.newActivityStub(
          ProcessingActivity.class,
          ActivityOptions.newBuilder()
              .setStartToCloseTimeout(Duration.ofSeconds(30))
              .build());

  @Override
  public ProcessingReport processWithErrorHandling(List<String> items) {
    List<Promise<Result>> promises = new ArrayList<>();

    for (String item : items) {
      Promise<Result> promise = Async.function(() -> {
        try {
          return Result.succeeded(item, activity.process(item));
        } catch (ActivityFailure e) {
          return Result.failed(item, e.getMessage());
        }
      });
      promises.add(promise);
    }

    Promise.allOf(promises).get();

    List<Result> results = promises.stream().map(Promise::get).collect(Collectors.toList());
    return new ProcessingReport(results);
  }
}
// @@@SNIPEND
