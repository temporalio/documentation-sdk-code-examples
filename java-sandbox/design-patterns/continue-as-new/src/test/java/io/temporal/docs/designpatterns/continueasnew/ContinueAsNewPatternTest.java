package io.temporal.docs.designpatterns.continueasnew;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.temporal.api.enums.v1.EventType;
import io.temporal.api.history.v1.HistoryEvent;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ContinueAsNewPatternTest {
  private static final String TASK_QUEUE = "continue-as-new";

  private TestWorkflowEnvironment testEnv;
  private WorkflowClient client;

  @BeforeEach
  void setUp() {
    testEnv = TestWorkflowEnvironment.newInstance();
    Worker worker = testEnv.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(
        DataProcessorWorkflowImpl.class, DataProcessorWithSuggestionWorkflowImpl.class);
    worker.registerActivitiesImplementations(new DataActivities.Impl());
    testEnv.start();
    client = testEnv.getWorkflowClient();
  }

  @AfterEach
  void tearDown() {
    testEnv.close();
  }

  private <T> T stub(Class<T> type, String workflowId) {
    return client.newWorkflowStub(
        type, WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).setWorkflowId(workflowId).build());
  }

  /** Counts the runs by following each run's Continue-As-New event to the next. */
  private int runs(String workflowId, String firstRunId) {
    int runs = 1;
    for (String runId = firstRunId; ; runs++) {
      List<HistoryEvent> events = client.fetchHistory(workflowId, runId).getEvents();
      HistoryEvent last = events.get(events.size() - 1);
      if (last.getEventType() != EventType.EVENT_TYPE_WORKFLOW_EXECUTION_CONTINUED_AS_NEW) {
        return runs;
      }
      runId = last.getWorkflowExecutionContinuedAsNewEventAttributes().getNewExecutionRunId();
    }
  }

  @Test
  void fullBatchesContinueAsNewUntilTheDataRunsOut() {
    DataProcessorWorkflow workflow = stub(DataProcessorWorkflow.class, "data-java-batch");
    String firstRunId = WorkflowClient.start(workflow::processData, "", 0).getRunId();

    int total = WorkflowStub.fromTyped(workflow).getResult(Integer.class);

    assertEquals(DataActivities.Impl.TOTAL_RECORDS, total);
    assertEquals(3, runs("data-java-batch", firstRunId)); // 100 + 100 + 50 records
  }

  @Test
  void suggestionLoopProcessesEveryRecord() {
    // The in-memory test server doesn't suggest Continue-As-New at this history
    // size, so this checks that the loop processes every batch in one run.
    DataProcessorWithSuggestionWorkflow workflow =
        stub(DataProcessorWithSuggestionWorkflow.class, "data-java-suggested");

    assertEquals(DataActivities.Impl.TOTAL_RECORDS, workflow.processData("", 0));
  }
}
