package io.temporal.docs.designpatterns.eagerworkflowstart;

import io.temporal.activity.LocalActivityOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;

public class TransactionWorkflowImpl implements TransactionWorkflow {
  // Local Activities keep the whole Workflow in one Workflow Task.
  private final Activities activities =
      Workflow.newLocalActivityStub(
          Activities.class,
          LocalActivityOptions.newBuilder().setScheduleToCloseTimeout(Duration.ofSeconds(5)).build());

  @Override
  public Transaction processTransaction(TransactionRequest req) {
    Transaction tx = activities.validateTransaction(req);
    return activities.settleTransaction(tx);
  }
}
