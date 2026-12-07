package io.temporal.docs.designpatterns.approval;

import io.temporal.activity.ActivityOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;

// @@@SNIPSTART java-pattern-approval-escalation
public class EscalatingApprovalWorkflowImpl implements EscalatingApprovalWorkflow {
  private ApprovalData approvalData;
  private boolean escalated = false;

  @Override
  public String execute(String requestId, Duration initialTimeout) {
    // Wait for the first approval within the initial timeout
    boolean received = Workflow.await(initialTimeout, () -> approvalData != null);

    if (!received) {
      // No response in time: escalate to a manager, then wait longer
      escalated = true;
      sendEscalationNotification();

      // Extended wait for the escalated approval
      received = Workflow.await(Duration.ofHours(24), () -> approvalData != null);

      if (!received) {
        return "Escalation timeout - auto-rejected";
      }
    }

    String decision = approvalData.decision();
    String approver = approvalData.approver();
    String escalationNote = escalated ? " (escalated)" : "";

    return decision + " by " + approver + escalationNote;
  }

  @Override
  public void submitApproval(ApprovalData data) {
    this.approvalData = data;
  }

  private void sendEscalationNotification() {
    ActivityOptions options =
        ActivityOptions.newBuilder().setStartToCloseTimeout(Duration.ofSeconds(10)).build();
    NotificationActivities activities =
        Workflow.newActivityStub(NotificationActivities.class, options);
    activities.sendEscalationEmail();
  }
}
// @@@SNIPEND
