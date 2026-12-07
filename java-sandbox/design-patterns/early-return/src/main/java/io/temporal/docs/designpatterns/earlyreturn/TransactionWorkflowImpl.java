package io.temporal.docs.designpatterns.earlyreturn;

import io.temporal.activity.ActivityOptions;
import io.temporal.activity.LocalActivityOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;

// @@@SNIPSTART java-pattern-early-return-workflow
public class TransactionWorkflowImpl implements TransactionWorkflow {
  // Phase 1 runs as Local Activities; Phase 2 as regular Activities
  private final TransactionActivities localActivities =
      Workflow.newLocalActivityStub(
          TransactionActivities.class,
          LocalActivityOptions.newBuilder()
              .setScheduleToCloseTimeout(Duration.ofSeconds(5))
              .build());
  private final TransactionActivities activities =
      Workflow.newActivityStub(
          TransactionActivities.class,
          ActivityOptions.newBuilder().setStartToCloseTimeout(Duration.ofSeconds(30)).build());

  private boolean initDone = false;
  private Transaction tx;
  private Exception initError = null;

  @Override
  public TxResult processTransaction(TransactionRequest txRequest) {
    this.tx = localActivities.mintTransactionId(txRequest);

    // Phase 1: Fast synchronous initialization
    try {
      this.tx = localActivities.initTransaction(this.tx);
    } catch (Exception e) {
      initError = e;
    } finally {
      initDone = true; // Signal update handler
    }

    // Phase 2: Slow asynchronous completion
    if (initError != null) {
      activities.cancelTransaction(this.tx);
      return new TxResult("", "Transaction cancelled.");
    } else {
      activities.completeTransaction(this.tx);
      return new TxResult(this.tx.id(), "Transaction completed successfully.");
    }
  }

  @Override
  public TxResult returnInitResult() {
    Workflow.await(() -> initDone); // Wait for initialization
    if (initError != null) {
      throw Workflow.wrap(initError);
    }
    return new TxResult(tx.id(), "Initialization successful");
  }
}
// @@@SNIPEND
