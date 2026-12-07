package io.temporal.docs.designpatterns.fanoutchildworkflows;

// @@@SNIPSTART java-pattern-fanout-child-workflows-child
import io.temporal.activity.ActivityOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;

public class RecordBatchWorkflowImpl implements RecordBatchWorkflow {
  private final Activities activities =
      Workflow.newActivityStub(
          Activities.class,
          ActivityOptions.newBuilder().setStartToCloseTimeout(Duration.ofSeconds(10)).build());

  @Override
  public int run(int offset, int length) {
    int processed = 0;
    for (int i = offset; i < offset + length; i++) {
      activities.processRecord(i);
      processed++;
    }
    return processed;
  }
}
// @@@SNIPEND
