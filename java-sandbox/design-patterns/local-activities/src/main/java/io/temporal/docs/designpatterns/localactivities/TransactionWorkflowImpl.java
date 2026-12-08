package io.temporal.docs.designpatterns.localactivities;

// @@@SNIPSTART java-pattern-local-activities-workflow
import io.temporal.activity.LocalActivityOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;

public class TransactionWorkflowImpl implements TransactionWorkflow {
  // All activities run as local — no server round-trips.
  private final Activities activities =
      Workflow.newLocalActivityStub(
          Activities.class,
          LocalActivityOptions.newBuilder().setScheduleToCloseTimeout(Duration.ofSeconds(10)).build());

  @Override
  public Transaction processTransaction(TransactionRequest req) {
    Transaction tx = activities.validateTransaction(req);
    tx = activities.reserveFunds(tx);
    return activities.settleTransaction(tx);
  }
}
// @@@SNIPEND
