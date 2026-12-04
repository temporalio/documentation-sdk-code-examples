package io.temporal.docs.designpatterns.parallelexecution;

import io.temporal.activity.ActivityOptions;
import io.temporal.workflow.Async;
import io.temporal.workflow.Promise;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

// @@@SNIPSTART java-pattern-parallel-execution-batch
public class BatchWorkflowImpl implements BatchWorkflow {
  private final ProcessingActivity activity =
      Workflow.newActivityStub(
          ProcessingActivity.class,
          ActivityOptions.newBuilder()
              .setStartToCloseTimeout(Duration.ofSeconds(30))
              .build());

  @Override
  public BatchResult processBatch(List<String> items, int maxParallel) {
    List<String> results = new ArrayList<>();

    for (int i = 0; i < items.size(); i += maxParallel) {
      int end = Math.min(i + maxParallel, items.size());
      List<String> batch = items.subList(i, end);

      List<Promise<String>> promises = batch.stream()
          .map(item -> Async.function(activity::process, item))
          .collect(Collectors.toList());

      Promise.allOf(promises).get();
      results.addAll(promises.stream().map(Promise::get).collect(Collectors.toList()));
    }

    return new BatchResult(results);
  }
}
// @@@SNIPEND
