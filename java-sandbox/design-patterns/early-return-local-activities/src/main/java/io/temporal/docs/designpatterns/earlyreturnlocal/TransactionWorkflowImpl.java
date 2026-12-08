package io.temporal.docs.designpatterns.earlyreturnlocal;

// @@@SNIPSTART java-pattern-early-return-local-activities-workflow
import io.temporal.activity.ActivityOptions;
import io.temporal.activity.LocalActivityOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;

public class TransactionWorkflowImpl implements TransactionWorkflow {
  // Phase 1: local activities — zero server round-trips on the hot path.
  private final Activities localActivities =
      Workflow.newLocalActivityStub(
          Activities.class,
          LocalActivityOptions.newBuilder().setScheduleToCloseTimeout(Duration.ofSeconds(5)).build());
  // Phase 2: regular activities — background settlement.
  private final Activities activities =
      Workflow.newActivityStub(
          Activities.class,
          ActivityOptions.newBuilder().setStartToCloseTimeout(Duration.ofSeconds(30)).build());

  private Transaction tx;
  private boolean phase1Done = false;
  private RuntimeException phase1Error = null;

  @Override
  public Transaction getResult(TransactionRequest req) {
    // Update handler: wait for Phase 1 before returning.
    Workflow.await(() -> phase1Done);
    if (phase1Error != null) throw phase1Error;
    return tx;
  }

  @Override
  public void processTransaction(TransactionRequest req) {
    try {
      tx = localActivities.validateTransaction(req);
      tx = localActivities.initTransaction(tx);
    } catch (RuntimeException e) {
      phase1Error = e;
    } finally {
      phase1Done = true;
    }

    if (phase1Error != null) {
      // Compensate only if validation produced a transaction.
      if (tx != null) {
        activities.cancelTransaction(tx);
      }
      return;
    }
    // Phase 2: regular activity in the background.
    activities.completeTransaction(tx);
  }
}
// @@@SNIPEND
