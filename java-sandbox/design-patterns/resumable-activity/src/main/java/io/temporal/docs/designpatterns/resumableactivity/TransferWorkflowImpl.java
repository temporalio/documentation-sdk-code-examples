package io.temporal.docs.designpatterns.resumableactivity;

// @@@SNIPSTART java-pattern-resumable-activity-workflow
import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.common.SearchAttributeKey;
import io.temporal.failure.ActivityFailure;
import io.temporal.workflow.Workflow;
import java.time.Duration;

public class TransferWorkflowImpl implements TransferWorkflow {
  private String status = "PENDING";
  private String correctedAccount;
  private Boolean approval;

  private final TransferActivities activities =
      Workflow.newActivityStub(
          TransferActivities.class,
          ActivityOptions.newBuilder()
              .setStartToCloseTimeout(Duration.ofSeconds(30))
              .setRetryOptions(RetryOptions.newBuilder().setMaximumAttempts(3).build())
              .build());

  @Override
  public String run(TransferInput input) {
    String account = input.getToAccount();
    int correctionCount = 0;

    while (true) {
      status = "TRANSFERRING";
      try {
        activities.executeTransfer(
            new TransferInput(input.getFromAccount(), account, input.getAmount()));
        break; // Activity succeeded — exit the correction loop
      } catch (ActivityFailure e) {
        correctionCount++;
        if (correctionCount > 5) { // for long correction cycles, consider Continue As New
          status = "FAILED";
          Workflow.upsertTypedSearchAttributes(
              SearchAttributeKey.forKeyword("TransferStatus").valueSet(status));
          throw e;
        }
        status = "AWAITING_CORRECTION";
        Workflow.upsertTypedSearchAttributes(
            SearchAttributeKey.forKeyword("TransferStatus").valueSet(status));
        Workflow.getLogger(getClass())
            .warn("Transfer failed — waiting for account correction: " + account);
        // Park until the admin sends a correction signal
        Workflow.await(() -> correctedAccount != null);
        account = correctedAccount;
        correctedAccount = null;
      }
    }

    status = "AWAITING_APPROVAL";
    Workflow.await(() -> approval != null);

    if (approval) {
      status = "COMPLETED";
      return String.format("Transfer of %.2f to %s completed", input.getAmount(), account);
    }
    status = "REJECTED";
    return "Transfer rejected by client";
  }

  @Override
  public void retryWithCorrection(String account) {
    this.correctedAccount = account;
  }

  @Override
  public void approve(boolean decision) {
    this.approval = decision;
  }

  @Override
  public String getStatus() {
    return status;
  }
}
// @@@SNIPEND
