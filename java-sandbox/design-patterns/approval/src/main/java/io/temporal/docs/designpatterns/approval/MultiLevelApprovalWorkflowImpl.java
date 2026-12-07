package io.temporal.docs.designpatterns.approval;

import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

// @@@SNIPSTART java-pattern-approval-multi-level-workflow
public class MultiLevelApprovalWorkflowImpl implements MultiLevelApprovalWorkflow {
  private List<MultiLevelApprovalData> approvals = new ArrayList<>();
  private String[] requiredLevels = {"L1", "L2", "L3"};

  @Override
  public String execute(String requestId, Duration timeoutPerLevel) {
    // Require approval at each level in sequence
    for (String level : requiredLevels) {
      // Wait for a Signal carrying this level's approval
      boolean received = Workflow.await(timeoutPerLevel, () -> hasApprovalForLevel(level));

      if (!received) {
        return "Timeout at " + level;
      }

      MultiLevelApprovalData approval = getApprovalForLevel(level);
      // Stop the chain early if any level rejects
      if (approval.decision().equals("REJECTED")) {
        return "Rejected at " + level + " by " + approval.approver();
      }
    }

    return "Fully approved through all levels";
  }

  // Signal handler: collect each level's approval as it arrives
  @Override
  public void submitApproval(MultiLevelApprovalData data) {
    approvals.add(data);
  }

  private boolean hasApprovalForLevel(String level) {
    return approvals.stream().anyMatch(a -> a.level().equals(level));
  }

  private MultiLevelApprovalData getApprovalForLevel(String level) {
    return approvals.stream().filter(a -> a.level().equals(level)).findFirst().orElse(null);
  }
}
// @@@SNIPEND
