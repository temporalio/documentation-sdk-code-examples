package io.temporal.docs.designpatterns.entityworkflow;

import io.temporal.workflow.QueryMethod;
import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.UpdateMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

// @@@SNIPSTART java-pattern-entity-workflow-workflow-interface
@WorkflowInterface
public interface UserAccountWorkflow {
  @WorkflowMethod
  void run(UserAccountInput input);

  @UpdateMethod
  void updateProfile(ProfileData data);

  @UpdateMethod
  void changeEmail(String newEmail);

  @SignalMethod
  void suspend();

  @SignalMethod
  void reactivate();

  @SignalMethod
  void delete();

  @QueryMethod
  UserState getState();
}
// @@@SNIPEND
