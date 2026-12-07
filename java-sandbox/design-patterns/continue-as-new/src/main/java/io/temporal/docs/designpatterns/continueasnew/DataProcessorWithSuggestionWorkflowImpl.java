package io.temporal.docs.designpatterns.continueasnew;

import io.temporal.activity.ActivityOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.util.List;

// @@@SNIPSTART java-pattern-continue-as-new-suggested
public class DataProcessorWithSuggestionWorkflowImpl
    implements DataProcessorWithSuggestionWorkflow {
  private static final int BATCH_SIZE = 100;

  private final DataActivities activities =
      Workflow.newActivityStub(
          DataActivities.class,
          ActivityOptions.newBuilder().setStartToCloseTimeout(Duration.ofMinutes(1)).build());

  @Override
  public int processData(String cursor, int totalProcessed) {
    while (true) {
      List<Record> batch = activities.fetchBatch(cursor, BATCH_SIZE);

      for (Record record : batch) {
        activities.process(record);
        totalProcessed++;
        cursor = record.getId();

        // Check if history is getting large
        if (Workflow.getInfo().isContinueAsNewSuggested()) {
          DataProcessorWithSuggestionWorkflow continueAsNew =
              Workflow.newContinueAsNewStub(DataProcessorWithSuggestionWorkflow.class);
          continueAsNew.processData(cursor, totalProcessed);
        }
      }

      if (batch.size() < BATCH_SIZE) {
        // No more data to process
        return totalProcessed;
      }
    }
  }
}
// @@@SNIPEND
