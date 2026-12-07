package io.temporal.docs.designpatterns.updatabletimer;

import io.temporal.workflow.Workflow;
import java.time.Duration;

// @@@SNIPSTART java-pattern-updatable-timer-approval
public class ApprovalWorkflowImpl implements ApprovalWorkflow {
  private boolean approved = false;
  private String status = "PENDING";

  @Override
  public String execute(long approvalDeadline) {
    Workflow.await(
        Duration.ofMillis(approvalDeadline - Workflow.currentTimeMillis()), () -> approved);

    if (approved) {
      status = "APPROVED";
    } else {
      status = "REJECTED";
    }
    return status;
  }

  @Override
  public void approve() {
    approved = true;
  }

  @Override
  public String getStatus() {
    return status;
  }
}
// @@@SNIPEND
