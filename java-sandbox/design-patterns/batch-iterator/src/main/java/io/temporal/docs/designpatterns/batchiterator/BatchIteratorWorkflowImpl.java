package io.temporal.docs.designpatterns.batchiterator;

// @@@SNIPSTART java-pattern-batch-iterator-workflow
import io.temporal.activity.ActivityOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.util.List;

public class BatchIteratorWorkflowImpl implements BatchIteratorWorkflow {
  private final Activities activities =
      Workflow.newActivityStub(
          Activities.class,
          ActivityOptions.newBuilder().setStartToCloseTimeout(Duration.ofSeconds(10)).build());

  @Override
  public int run(int offset, int totalProcessed) {
    List<Record> page = activities.fetchPage(offset, Shared.PAGE_SIZE);

    for (Record record : page) {
      activities.processRecord(record);
      totalProcessed++;
    }

    Workflow.getLogger(BatchIteratorWorkflowImpl.class)
        .info(
            "Processed page at offset "
                + offset
                + " ("
                + page.size()
                + " records, total: "
                + totalProcessed
                + ")");

    if (page.size() == Shared.PAGE_SIZE) {
      BatchIteratorWorkflow next = Workflow.newContinueAsNewStub(BatchIteratorWorkflow.class);
      next.run(offset + Shared.PAGE_SIZE, totalProcessed);
    }

    return totalProcessed;
  }
}
// @@@SNIPEND
