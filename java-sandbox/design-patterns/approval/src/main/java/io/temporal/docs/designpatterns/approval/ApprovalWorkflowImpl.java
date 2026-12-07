package io.temporal.docs.designpatterns.approval;

import io.temporal.workflow.Workflow;
import java.time.Duration;

// @@@SNIPSTART java-pattern-approval-workflow
public class ApprovalWorkflowImpl implements ApprovalWorkflow {
  private ApprovalData approvalData;
  private String status = "PENDING";

  @Override
  public String execute(String requestId, Duration timeout) {
    // Block until the Signal sets approvalData, or time out (returns false)
    boolean approved = Workflow.await(timeout, () -> approvalData != null);

    if (approved) {
      status = approvalData.decision();
      return "Request " + requestId + " " + status + " by " + approvalData.approver();
    } else {
      status = "TIMEOUT";
      return "Request " + requestId + " timed out";
    }
  }

  // Signal handler: an external approver submits the decision
  @Override
  public void submitApproval(ApprovalData data) {
    this.approvalData = data;
  }

  // Query handler: read current status without mutating state
  @Override
  public String getStatus() {
    return status;
  }
}
// @@@SNIPEND
