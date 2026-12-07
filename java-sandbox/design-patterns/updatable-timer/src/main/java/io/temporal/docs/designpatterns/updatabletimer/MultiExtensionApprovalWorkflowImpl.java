package io.temporal.docs.designpatterns.updatabletimer;

// @@@SNIPSTART java-pattern-updatable-timer-multi-extension
public class MultiExtensionApprovalWorkflowImpl implements MultiExtensionApprovalWorkflow {
  private UpdatableTimer timer = new UpdatableTimer();
  private boolean approved = false;
  private boolean rejected = false;

  @Override
  public String execute(long initialDeadline) {
    timer.sleepUntil(initialDeadline);

    if (!approved) {
      rejected = true;
    }
    return rejected ? "REJECTED" : "APPROVED";
  }

  @Override
  public void extendDeadline(long newDeadline) {
    if (!approved && !rejected) {
      timer.updateWakeUpTime(newDeadline);
    }
  }

  @Override
  public void approve() {
    approved = true;
  }
}
// @@@SNIPEND
