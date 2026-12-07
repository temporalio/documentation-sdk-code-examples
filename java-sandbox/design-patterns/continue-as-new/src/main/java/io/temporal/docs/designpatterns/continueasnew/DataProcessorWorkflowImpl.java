package io.temporal.docs.designpatterns.continueasnew;

import io.temporal.activity.ActivityOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.util.List;

// @@@SNIPSTART java-pattern-continue-as-new-batch
public class DataProcessorWorkflowImpl implements DataProcessorWorkflow {
  private static final int BATCH_SIZE = 100;

  private final DataActivities activities =
      Workflow.newActivityStub(
          DataActivities.class,
          ActivityOptions.newBuilder().setStartToCloseTimeout(Duration.ofMinutes(1)).build());

  @Override
  public int processData(String cursor, int totalProcessed) {
    List<Record> batch = activities.fetchBatch(cursor, BATCH_SIZE);

    for (Record record : batch) {
      activities.process(record);
      totalProcessed++;
      cursor = record.getId();
    }

    if (batch.size() == BATCH_SIZE) {
      // More data to process - continue as new with updated state
      DataProcessorWorkflow continueAsNew =
          Workflow.newContinueAsNewStub(DataProcessorWorkflow.class);
      continueAsNew.processData(cursor, totalProcessed);
    }
    // Otherwise complete normally
    return totalProcessed;
  }
}
// @@@SNIPEND
